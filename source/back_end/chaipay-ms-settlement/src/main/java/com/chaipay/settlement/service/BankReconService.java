package com.chaipay.settlement.service;

import com.chaipay.channel.chaibank.ChaiBankDtos;
import com.chaipay.channel.chaibank.ChaiBankService;
import com.chaipay.common.exception.BizException;
import com.chaipay.settlement.entity.BankReconDiff;
import com.chaipay.settlement.entity.BankReconFile;
import com.chaipay.settlement.entity.BankReconLine;
import com.chaipay.settlement.entity.SettlementBatch;
import com.chaipay.settlement.entity.SettlementPayout;
import com.chaipay.settlement.repository.BankReconDiffRepository;
import com.chaipay.settlement.repository.BankReconFileRepository;
import com.chaipay.settlement.repository.BankReconLineRepository;
import com.chaipay.settlement.repository.SettlementBatchRepository;
import com.chaipay.settlement.repository.SettlementPayoutRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 银行对账：拉日终文件 → 核头尾 → 解析落库 → 按业务单号勾对 → 出差异。
 *
 * <p>勾对的锚是「业务单号」而不是金额：金额相同但单号不同的两笔不能互相抵扣，
 * 否则差异会被金额碰巧相等掩盖，等到长款短款暴露时已经查不清了。
 */
@Service
public class BankReconService {

    private static final Logger log = LoggerFactory.getLogger(BankReconService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final ChaiBankService chaiBank;
    private final BankReconFileRepository files;
    private final BankReconLineRepository lines;
    private final BankReconDiffRepository diffs;
    private final SettlementBatchRepository batches;
    private final SettlementPayoutRepository payouts;

    public BankReconService(ChaiBankService chaiBank, BankReconFileRepository files, BankReconLineRepository lines,
                            BankReconDiffRepository diffs, SettlementBatchRepository batches,
                            SettlementPayoutRepository payouts) {
        this.chaiBank = chaiBank;
        this.files = files;
        this.lines = lines;
        this.diffs = diffs;
        this.batches = batches;
        this.payouts = payouts;
    }

    /**
     * 拉取某日全部法人的对账文件并完成勾对。
     *
     * @param date 业务日期，空取当天
     * @return 各法人文件登记
     */
    @Transactional
    public List<BankReconFile> fetch(LocalDate date) {
        return fetch(date, null);
    }

    /**
     * 拉取某日对账文件并完成勾对，可只重跑单个法人（按渠道/主体重跑）。
     *
     * <p>重跑同一份文件时，运营已人工核销的差异结论由 {@link ReconResolutionPreserver} 保留，
     * 不会因为「先删后重建」被冲掉。
     *
     * @param date  业务日期，空取当天
     * @param orgNo 指定法人号，空表示全部法人
     * @return 文件登记
     */
    @Transactional
    public List<BankReconFile> fetch(LocalDate date, String orgNo) {
        if (!chaiBank.enabled()) {
            throw new BizException("未启用银行对接，无法拉取对账文件");
        }
        LocalDate day = date == null ? LocalDate.now() : date;
        List<ChaiBankDtos.BankOrg> orgs = new ArrayList<>(chaiBank.orgs());
        if (orgNo != null && !orgNo.isBlank()) {
            orgs.removeIf(o -> !orgNo.equals(o.orgNo()));
            if (orgs.isEmpty()) {
                throw new BizException("银行法人不存在：" + orgNo);
            }
        }
        List<BankReconFile> result = new ArrayList<>();
        for (ChaiBankDtos.BankOrg org : orgs) {
            ChaiBankDtos.BankReconFile bankFile = chaiBank.generateReconFile(org.orgNo(), day);
            result.add(importFile(bankFile, day));
        }
        return result;
    }

    /** 文件列表。 */
    public List<BankReconFile> listFiles(int limit) {
        return files.listRecent(Math.min(Math.max(limit, 1), 100));
    }

    /** 某份文件的明细。 */
    public List<BankReconLine> listLines(String fileNo) {
        return lines.listByFile(fileNo);
    }

    /** 某份文件的差异；不传文件号则给全部未处理差异。 */
    public List<BankReconDiff> listDiffs(String fileNo) {
        return fileNo == null || fileNo.isBlank() ? diffs.listOpen() : diffs.listByFile(fileNo);
    }

    /**
     * 处置一条差异：只改状态与备注，不动金额。
     *
     * @param id     差异 ID
     * @param remark 核实结论
     */
    public void resolve(Long id, String remark) {
        BankReconDiff diff = diffs.selectById(id);
        if (diff == null) {
            throw new BizException("差异不存在：" + id);
        }
        diff.setStatus("RESOLVED");
        diff.setRemark(remark == null || remark.isBlank() ? diff.getRemark() : remark);
        diffs.updateById(diff);
    }

    /* ---------------- 解析与勾对 ---------------- */

    private BankReconFile importFile(ChaiBankDtos.BankReconFile bankFile, LocalDate day) {
        String content = chaiBank.reconFileContent(bankFile.fileNo());
        Parsed parsed = parse(content);
        BankReconFile file = files.findByFileNo(bankFile.fileNo()).orElseGet(BankReconFile::new);
        file.setFileNo(bankFile.fileNo());
        file.setOrgNo(bankFile.orgNo());
        file.setBizDate(day);
        file.setFileName(bankFile.fileName());
        file.setLineCount(parsed.count);
        file.setCreditMinor(parsed.credit);
        file.setDebitMinor(parsed.debit);
        file.setChecksum(parsed.checksum);
        file.setChecksumOk(parsed.ok);
        file.setFetchTime(LocalDateTime.now());

        if (!parsed.ok) {
            // 文件校验失败：不删旧明细与人工核销结论，只登记这次被拒，等运营重新下发正确文件
            file.setStatus("REJECTED");
            persist(file);
            log.warn("bank recon file rejected fileNo={} reason={} (保留上一轮明细与核销结论)",
                     file.getFileNo(), parsed.reason);
            return file;
        }

        // 重跑保护：删旧差异前，先把已人工核销的结论按业务键留一份快照
        Map<String, BankReconDiff> resolvedSnapshot =
                ReconResolutionPreserver.indexResolved(diffs.listByFile(file.getFileNo()));

        file.setStatus("PARSED");
        persist(file);

        ImportContext ctx = new ImportContext(file.getFileNo(), accountsOf(file.getOrgNo()));
        for (BankReconLine line : parsed.lines) {
            line.setFileNo(file.getFileNo());
            match(line, ctx);
            if ("MATCHED".equals(line.getMatchStatus()) || "IGNORED".equals(line.getMatchStatus())) {
                ctx.matched++;
            } else {
                ctx.diffCount++;
            }
        }
        ctx.diffCount += platformOnly(ctx, day);

        // 差异先在内存算完并恢复人工核销结论，再统一删旧、落新，避免「删了人工结论才发现文件有问题」
        ReconResolutionPreserver.apply(resolvedSnapshot, ctx.pendingDiffs);
        lines.deleteByFile(file.getFileNo());
        diffs.deleteByFile(file.getFileNo());
        for (BankReconLine line : parsed.lines) {
            lines.insert(line);
        }
        for (BankReconDiff diff : ctx.pendingDiffs) {
            diffs.insert(diff);
        }

        file.setMatchedCount(ctx.matched);
        file.setDiffCount(ctx.diffCount);
        files.updateById(file);
        log.info("bank recon done fileNo={} org={} lines={} matched={} diff={} preservedResolutions={}",
                 file.getFileNo(), file.getOrgNo(), file.getLineCount(), ctx.matched, ctx.diffCount,
                 resolvedSnapshot.size());
        return file;
    }

    /** 一次文件导入的「在内存算完再统一落库」上下文。 */
    private static final class ImportContext {
        private final String fileNo;
        private final Set<String> orgAccounts;
        private final Set<String> matchedRefs = new HashSet<>();
        private final List<BankReconDiff> pendingDiffs = new ArrayList<>();
        private int matched;
        private int diffCount;

        private ImportContext(String fileNo, Set<String> orgAccounts) {
            this.fileNo = fileNo;
            this.orgAccounts = orgAccounts;
        }
    }

    private void persist(BankReconFile file) {
        if (file.getId() == null) {
            files.insert(file);
        } else {
            files.updateById(file);
        }
    }

    /** 单笔勾对：批次优先（收款），其次出款单（付款）。 */
    private void match(BankReconLine line, ImportContext ctx) {
        if ("OPENING".equals(line.getBizType())) {
            line.setMatchStatus("IGNORED");
            return;
        }
        String ref = line.getRefNo();
        if (ref == null || ref.isBlank()) {
            line.setMatchStatus("BANK_ONLY");
            diff(ctx, line, "BANK_ONLY", 0, "银行流水未带业务单号，无法自动勾对");
            return;
        }
        var batch = batches.findByBatchNo(ref);
        if (batch.isPresent()) {
            SettlementBatch b = batch.get();
            settle(line, ctx, ref, b.getNetMinor(), b.getStatus().name());
            return;
        }
        var payout = payouts.findByPayoutNo(ref);
        if (payout.isPresent()) {
            SettlementPayout p = payout.get();
            settle(line, ctx, ref, p.getNetMinor(), p.getStatus().name());
            return;
        }
        line.setMatchStatus("BANK_ONLY");
        diff(ctx, line, "BANK_ONLY", 0, "银行有、平台无该业务单号");
    }

    private void settle(BankReconLine line, ImportContext ctx, String ref,
                        long internalMinor, String internalStatus) {
        line.setInternalRef(ref);
        ctx.matchedRefs.add(ref);
        long bankMinor = line.getAmountMinor() == null ? 0 : line.getAmountMinor();
        if (bankMinor == internalMinor) {
            line.setMatchStatus("MATCHED");
            return;
        }
        line.setMatchStatus("AMOUNT_DIFF");
        diff(ctx, line, "AMOUNT_DIFF", internalMinor,
             "金额不符（平台单状态 " + internalStatus + "）");
    }

    /** 平台有、银行没有：按业务单号反查，且只看属于该法人账户的单据。 */
    private int platformOnly(ImportContext ctx, LocalDate day) {
        int count = 0;
        for (SettlementBatch b : batches.findBySettleDateOrderByIdDesc(day)) {
            if (b.getBankCreditedAt() == null || ctx.matchedRefs.contains(b.getBatchNo())
                    || !ctx.orgAccounts.contains(b.getBankAccountNo())) {
                continue;
            }
            ctx.pendingDiffs.add(buildDiff(ctx.fileNo, null, b.getBatchNo(), "PLATFORM_ONLY", 0, b.getNetMinor(),
                    "平台已确认入账，银行文件无此笔"));
            count++;
        }
        for (SettlementPayout p : payouts.findAllByOrderByIdDesc()) {
            if (p.getCompletedAt() == null || !p.getCompletedAt().toLocalDate().equals(day)
                    || ctx.matchedRefs.contains(p.getPayoutNo())
                    || !ctx.orgAccounts.contains(p.getSettleAccountNo())) {
                continue;
            }
            ctx.pendingDiffs.add(buildDiff(ctx.fileNo, null, p.getPayoutNo(), "PLATFORM_ONLY", 0, p.getNetMinor(),
                    "平台已出款成功，银行文件无此笔"));
            count++;
        }
        return count;
    }

    /** 某法人名下的银行账号，用来把平台单据归到对应法人的文件里。 */
    private Set<String> accountsOf(String orgNo) {
        Set<String> set = new HashSet<>();
        for (ChaiBankDtos.BankAccount a : chaiBank.accounts()) {
            if (orgNo.equals(a.orgNo())) {
                set.add(a.accountNo());
            }
        }
        return set;
    }

    private void diff(ImportContext ctx, BankReconLine line, String type, long internalMinor, String remark) {
        long bankMinor = line.getAmountMinor() == null ? 0 : line.getAmountMinor();
        ctx.pendingDiffs.add(buildDiff(ctx.fileNo, line.getSeq(), line.getRefNo(), type,
                bankMinor, internalMinor, remark));
    }

    private BankReconDiff buildDiff(String fileNo, Integer seq, String refNo, String type,
                                    long bankMinor, long internalMinor, String remark) {
        BankReconDiff d = new BankReconDiff();
        d.setFileNo(fileNo);
        d.setSeq(seq);
        d.setRefNo(refNo);
        d.setDiffType(type);
        d.setBankAmountMinor(bankMinor);
        d.setInternalAmountMinor(internalMinor);
        d.setDiffMinor(bankMinor - internalMinor);
        d.setRemark(remark);
        d.setStatus("OPEN");
        return d;
    }

    /**
     * 解析三段文件并校验：头尾笔数合计必须一致，校验值必须复算一致。
     */
    private Parsed parse(String content) {
        Parsed parsed = new Parsed();
        String[] rows = content.split("\n");
        for (String row : rows) {
            String[] f = row.trim().split("\\|", -1);
            if (f.length == 0 || f[0].isEmpty()) {
                continue;
            }
            switch (f[0]) {
                case "HDR" -> {
                    parsed.fileNo = f[1];
                    parsed.count = Integer.parseInt(f[6]);
                    parsed.credit = Long.parseLong(f[7]);
                    parsed.debit = Long.parseLong(f[8]);
                }
                case "DTL" -> parsed.lines.add(parseLine(f));
                case "TRL" -> {
                    parsed.trailerCount = Integer.parseInt(f[1]);
                    parsed.trailerCredit = Long.parseLong(f[2]);
                    parsed.trailerDebit = Long.parseLong(f[3]);
                    parsed.checksum = f[4];
                }
                default -> {
                    return rejected("文件含未知行类型：" + f[0]);
                }
            }
        }
        if (parsed.lines.size() != parsed.count) {
            return rejected("头笔数 " + parsed.count + " 与明细 " + parsed.lines.size() + " 不符");
        }
        if (parsed.trailerCount != parsed.count || parsed.trailerCredit != parsed.credit
                || parsed.trailerDebit != parsed.debit) {
            return rejected("文件尾与文件头不一致");
        }
        long credit = parsed.lines.stream().filter(l -> "C".equals(l.getDirection()))
                .mapToLong(BankReconLine::getAmountMinor).sum();
        long debit = parsed.lines.stream().filter(l -> "D".equals(l.getDirection()))
                .mapToLong(BankReconLine::getAmountMinor).sum();
        if (credit != parsed.credit || debit != parsed.debit) {
            return rejected("明细合计与头信息不一致");
        }
        String expect = checksum(parsed.count, parsed.credit, parsed.debit);
        if (!expect.equalsIgnoreCase(parsed.checksum)) {
            return rejected("校验值不符，期望 " + expect + " 实际 " + parsed.checksum);
        }
        parsed.ok = true;
        return parsed;
    }

    private Parsed rejected(String reason) {
        Parsed p = new Parsed();
        p.ok = false;
        p.reason = reason;
        return p;
    }

    private BankReconLine parseLine(String[] f) {
        BankReconLine l = new BankReconLine();
        l.setSeq(Integer.parseInt(f[1]));
        l.setTxnNo(f[2]);
        l.setOccurredAt(f[3].isBlank() ? null : LocalDateTime.parse(f[3], TS));
        l.setAccountNo(f[4]);
        l.setDirection(f[5]);
        l.setAmountMinor(Long.parseLong(f[6]));
        l.setCurrency(f[7]);
        l.setBizType(f[8]);
        l.setRefNo(f[9]);
        l.setCounterpartyAccount(f[10]);
        l.setBalanceAfterMinor(f.length > 11 && !f[11].isBlank() ? Long.parseLong(f[11]) : 0L);
        l.setMatchStatus("UNMATCHED");
        return l;
    }

    /** 与银行侧同算法：笔数、贷记、借记混算，取低 32 位十六进制。 */
    private String checksum(int count, long credit, long debit) {
        long mixed = (credit * 31L + debit * 17L + count) & 0xFFFFFFFFL;
        return String.format("%08X", mixed);
    }

    /** 解析中间结果。 */
    private static final class Parsed {
        private String fileNo;
        private int count;
        private long credit;
        private long debit;
        private int trailerCount;
        private long trailerCredit;
        private long trailerDebit;
        private String checksum;
        private boolean ok;
        private String reason;
        private final List<BankReconLine> lines = new ArrayList<>();
    }
}