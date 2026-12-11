package com.chaipay.merchant.service;

import com.chaipay.common.base.PageParam;
import com.chaipay.common.base.PageResult;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.merchant.dto.MerchantPageQuery;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.entity.MerchantRateChange;
import com.chaipay.merchant.repository.MerchantRateChangeRepository;
import com.chaipay.merchant.repository.MerchantRepository;
import com.chaipay.merchant.vo.MerchantOptionVO;
import com.chaipay.merchant.vo.RateChangeVO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 商户服务：进件、状态变更、费率变更审批，以及收单前的前置校验。
 *
 * <p>费率不再提供直接改的入口：先提交变更申请，审核通过后才写回商户，
 * 申请、审核、生效三段都留痕，避免运营一个人把价格改掉。
 */
@Service
public class MerchantService {

    private static final Set<String> CHANGE_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final String PENDING = "PENDING";
    private static final String APPROVED = "APPROVED";
    private static final String REJECTED = "REJECTED";

    private final MerchantRepository repository;
    private final MerchantRateChangeRepository rateChanges;
    private final MerchantNoGenerator noGenerator;

    public MerchantService(MerchantRepository repository,
                           MerchantRateChangeRepository rateChanges,
                           MerchantNoGenerator noGenerator) {
        this.repository = repository;
        this.rateChanges = rateChanges;
        this.noGenerator = noGenerator;
    }

    /**
     * 商户进件：按注册国取号并落库，初始状态一律 ACTIVE。
     *
     * @param cmd 进件参数
     * @return 新建的商户
     */
    @Transactional
    public Merchant onboard(CreateMerchantCommand cmd) {
        String country = cmd.country() == null ? "" : cmd.country().trim().toUpperCase(Locale.ROOT);
        Merchant m = new Merchant();
        m.setMerchantNo(noGenerator.next(country));
        m.setName(cmd.name());
        m.setCountry(country);
        m.setSettlementCurrency(cmd.settlementCurrency().toUpperCase(Locale.ROOT));
        m.setMcc(cmd.mcc());
        m.setFeeRateBps(cmd.feeRateBps());
        m.setFixedFeeMinor(cmd.fixedFeeMinor());
        m.setRiskLevel(cmd.riskLevel() == null || cmd.riskLevel().isBlank()
                ? Enums.RiskLevel.NORMAL
                : Enums.RiskLevel.valueOf(cmd.riskLevel().trim().toUpperCase(Locale.ROOT)));
        m.setStatus(Enums.MerchantStatus.ACTIVE);
        return repository.save(m);
    }

    /**
     * 按商户号取商户，不存在抛 404。
     *
     * @param merchantNo 商户号
     * @return 商户实体
     */
    public Merchant require(String merchantNo) {
        return repository.findByMerchantNo(merchantNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "商户不存在：" + merchantNo));
    }

    /** 收款前置校验：停用/注销商户不允许再进新单，但存量退款、请款、清算照常跑 */
    public Merchant requireActive(String merchantNo) {
        Merchant merchant = require(merchantNo);
        if (merchant.getStatus() != Enums.MerchantStatus.ACTIVE) {
            throw new BizException(HttpStatus.CONFLICT, "商户当前状态不可收款：" + merchant.getStatus());
        }
        return merchant;
    }

    /**
     * 变更商户状态，仅允许 ACTIVE / SUSPENDED / CLOSED。
     *
     * @param merchantNo 商户号
     * @param status     目标状态
     * @return 更新后的商户
     */
    @Transactional
    public Merchant updateStatus(String merchantNo, String status) {
        Merchant merchant = require(merchantNo);
        Enums.MerchantStatus target;
        try {
            target = Enums.MerchantStatus.valueOf(status == null ? "" : status.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new BizException("非法状态：" + status + "（仅 ACTIVE / SUSPENDED / CLOSED）");
        }
        merchant.setStatus(target);
        return repository.save(merchant);
    }

    /**
     * 维护结算保证金口径：留存比例与观察天数。
     * 跑批计提与到期释放都读这两个字段，改完下一个结算周期生效。
     *
     * @param merchantNo 商户号
     * @param rateBps    留存比例，万分比，可空表示不变
     * @param holdDays   观察天数，可空表示不变
     * @return 更新后的商户
     */
    @Transactional
    public Merchant updateReserve(String merchantNo, Integer rateBps, Integer holdDays) {
        Merchant merchant = require(merchantNo);
        if (rateBps != null) {
            if (rateBps < 0 || rateBps > 10000) {
                throw new BizException("留存比例需在 0～10000 个万分点之间：" + rateBps);
            }
            merchant.setReserveRateBps(rateBps);
        }
        if (holdDays != null) {
            if (holdDays < 0 || holdDays > 365) {
                throw new BizException("保证金观察天数需在 0～365 之间：" + holdDays);
            }
            merchant.setReserveHoldDays(holdDays);
        }
        return repository.save(merchant);
    }

    /** 商户列表，按进件时间倒序。 */
    public List<Merchant> list() {
        return repository.findAllByOrderByCreatedAtDescIdDesc();
    }

    /**
     * 后台分页检索。万级商户不能一次全量下发，列表统一走这个接口。
     *
     * @param query 关键字、注册地、状态与分页参数
     * @return 分页结果
     */
    public PageResult<Merchant> page(MerchantPageQuery query) {
        String keyword = blankToNull(query.getKeyword());
        String country = blankToNull(query.getCountry());
        String status = blankToNull(query.getStatus());
        Enums.MerchantStatus statusFilter = null;
        if (status != null) {
            try {
                statusFilter = Enums.MerchantStatus.valueOf(status.toUpperCase(Locale.ROOT));
            } catch (RuntimeException e) {
                throw new BizException("非法状态：" + status);
            }
        }
        Page<Merchant> page = repository.search(
                keyword == null ? null : "%" + keyword.toLowerCase(Locale.ROOT) + "%",
                country == null ? null : country.toUpperCase(Locale.ROOT),
                statusFilter,
                query.toPageable());
        return PageResult.of(page);
    }

    /**
     * 商户下拉选项，按关键字远程检索前 N 条。
     *
     * @param keyword 商户号或名称关键字，可空
     * @param limit   返回条数，默认 20，最多 50
     * @return 选项列表
     */
    public List<MerchantOptionVO> options(String keyword, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        String kw = blankToNull(keyword);
        return repository.searchOptions(kw == null ? null : "%" + kw.toLowerCase(Locale.ROOT) + "%",
                        PageRequest.of(0, size))
                .stream()
                .map(m -> new MerchantOptionVO(m.getMerchantNo(), m.getName(), m.getCountry(),
                        m.getSettlementCurrency()))
                .toList();
    }

    /**
     * 提交费率变更申请。同一商户只能有一条待审核申请，且新旧费率不能完全一样。
     *
     * @param merchantNo    商户号
     * @param feeRateBps    调整后费率（万分比）
     * @param fixedFeeMinor 调整后固定手续费
     * @param reason        变更原因
     * @param operator      申请人
     * @return 新建的申请
     */
    @Transactional
    public MerchantRateChange submitRateChange(String merchantNo, int feeRateBps, long fixedFeeMinor,
                                               String reason, String operator) {
        if (feeRateBps < 0 || feeRateBps > 10000) {
            throw new BizException("费率必须在 0~10000 bps（即 0~100%）之间");
        }
        if (fixedFeeMinor < 0) {
            throw new BizException("固定手续费不能为负数");
        }
        Merchant merchant = require(merchantNo);
        if (merchant.getFeeRateBps() == feeRateBps && merchant.getFixedFeeMinor() == fixedFeeMinor) {
            throw new BizException("新费率与当前一致，无需调整");
        }
        rateChanges.findFirstByMerchantNoAndStatusOrderByIdDesc(merchantNo, Enums.RateChangeStatus.PENDING)
                .ifPresent(r -> {
                    throw new BizException(HttpStatus.CONFLICT,
                            "该商户已有待审核的费率申请：" + r.getChangeNo() + "，请审核完成后再提交");
                });
        LocalDateTime now = LocalDateTime.now();
        MerchantRateChange change = new MerchantRateChange();
        change.setChangeNo(IdGen.next("FRC"));
        change.setMerchantNo(merchantNo);
        change.setBeforeRateBps(merchant.getFeeRateBps());
        change.setAfterRateBps(feeRateBps);
        change.setBeforeFixedFeeMinor(merchant.getFixedFeeMinor());
        change.setAfterFixedFeeMinor(fixedFeeMinor);
        change.setReason(reason.trim());
        change.setStatus(Enums.RateChangeStatus.PENDING);
        change.setRequestedBy(operator);
        change.setRequestedAt(now);
        change.setEffectiveAt(now);
        return rateChanges.save(change);
    }

    /**
     * 审核通过：先把新费率写回商户，再关掉申请单，两步在同一个事务里。
     *
     * @param changeNo 变更单号
     * @param operator 审核人
     * @param remark   审核意见
     * @return 审核后的申请
     */
    @Transactional
    public MerchantRateChange approveRateChange(String changeNo, String operator, String remark) {
        MerchantRateChange change = requireChange(changeNo);
        if (change.getStatus() != Enums.RateChangeStatus.PENDING) {
            throw new BizException(HttpStatus.CONFLICT, "该申请已处理，当前状态：" + change.getStatus());
        }
        Merchant merchant = require(change.getMerchantNo());
        merchant.setFeeRateBps(change.getAfterRateBps());
        merchant.setFixedFeeMinor(change.getAfterFixedFeeMinor());
        repository.save(merchant);

        LocalDateTime now = LocalDateTime.now();
        change.setStatus(Enums.RateChangeStatus.APPROVED);
        change.setReviewedBy(operator);
        change.setReviewedAt(now);
        change.setReviewRemark(selfRemark(change, operator, remark));
        change.setEffectiveAt(now);
        return rateChanges.save(change);
    }

    /**
     * 审核驳回：只关单，不动商户费率。
     *
     * @param changeNo 变更单号
     * @param operator 审核人
     * @param remark   驳回原因
     * @return 审核后的申请
     */
    @Transactional
    public MerchantRateChange rejectRateChange(String changeNo, String operator, String remark) {
        MerchantRateChange change = requireChange(changeNo);
        if (change.getStatus() != Enums.RateChangeStatus.PENDING) {
            throw new BizException(HttpStatus.CONFLICT, "该申请已处理，当前状态：" + change.getStatus());
        }
        change.setStatus(Enums.RateChangeStatus.REJECTED);
        change.setReviewedBy(operator);
        change.setReviewedAt(LocalDateTime.now());
        change.setReviewRemark(blankToNull(remark) == null ? "审核驳回" : remark.trim());
        return rateChanges.save(change);
    }

    /**
     * 费率变更分页：传商户号看单户历史，传状态看待审核池，都不传看全量。
     *
     * @param merchantNo 商户号，可空
     * @param status     状态，可空
     * @param param      分页参数
     * @return 分页结果
     */
    public PageResult<RateChangeVO> pageRateChanges(String merchantNo, String status, PageParam param) {
        Enums.RateChangeStatus st = null;
        if (status != null && !status.isBlank()) {
            try {
                st = Enums.RateChangeStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (RuntimeException e) {
                throw new BizException("非法状态：" + status + "（仅 PENDING / APPROVED / REJECTED）");
            }
        }
        String no = blankToNull(merchantNo);
        Page<MerchantRateChange> page;
        if (no != null) {
            page = rateChanges.findByMerchantNoOrderByIdDesc(no, param.toPageable());
        } else if (st != null) {
            page = rateChanges.findByStatusOrderByIdDesc(st, param.toPageable());
        } else {
            page = rateChanges.findAllByOrderByIdDesc(param.toPageable());
        }
        Map<String, Merchant> briefs = merchantBriefs(page.getContent());
        return PageResult.of(page, e -> {
            Merchant m = briefs.get(e.getMerchantNo());
            return RateChangeVO.of(e, m == null ? null : m.getName(),
                    m == null ? null : m.getSettlementCurrency());
        });
    }

    /** 待审核数量，页面角标用。 */
    public long pendingRateChangeCount() {
        return rateChanges.countByStatus(Enums.RateChangeStatus.PENDING);
    }

    private MerchantRateChange requireChange(String changeNo) {
        return rateChanges.findByChangeNo(changeNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "费率变更申请不存在：" + changeNo));
    }

    /** 申请人自己批自己的单，在审核意见里标出来，回看时一眼能发现。 */
    private String selfRemark(MerchantRateChange change, String operator, String remark) {
        String base = blankToNull(remark) == null ? "审核通过" : remark.trim();
        if (operator != null && operator.equals(change.getRequestedBy())) {
            return "申请人自审：" + base;
        }
        return base;
    }

    private Map<String, Merchant> merchantBriefs(List<MerchantRateChange> changes) {
        List<String> nos = changes.stream().map(MerchantRateChange::getMerchantNo).distinct().toList();
        if (nos.isEmpty()) {
            return Map.of();
        }
        Map<String, Merchant> briefs = new HashMap<>();
        repository.findAllByMerchantNoIn(nos).forEach(m -> briefs.put(m.getMerchantNo(), m));
        return briefs;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /**
     * 进件命令对象：把 controller 收到的 DTO 转成 service 层的入参，避免 service 直接依赖 Web 层 DTO。
     *
     * @param name               商户名称
     * @param country            注册地，ISO-3166 alpha-2
     * @param settlementCurrency 结算币种
     * @param mcc                行业类别码
     * @param feeRateBps         手续费万分比
     * @param fixedFeeMinor      固定手续费，最小单位
     * @param riskLevel          风控等级
     */
    public record CreateMerchantCommand(String name, String country, String settlementCurrency,
                                        String mcc, int feeRateBps, long fixedFeeMinor, String riskLevel) {
    }
}