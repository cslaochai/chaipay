package com.chaipay.settlement.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.settlement.entity.SettlementStatement;
import com.chaipay.settlement.repository.SettlementStatementRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 结算单冻结：批次 × 商户生成不可变口径，生成后净额与周期不再随明细变动。
 *
 * <p>用于替代「每次查询实时 SQL 分组」的历史口径漂移。幂等键取 批次号:商户号:币种，
 * 同一批次重复生成返回原结算单（历史口径冻结），复习与出款都读这份固定账单。
 */
@Service
public class SettlementStatementService {

    private final SettlementStatementRepository statements;

    public SettlementStatementService(SettlementStatementRepository statements) {
        this.statements = statements;
    }

    /**
     * 冻结一张结算单。已存在则直接返回，不改净额与周期（口径冻结）。
     *
     * @param freezeKey 幂等键，通常为 批次号:商户号:币种
     * @param merchantNo 商户号
     * @param periodStart 周期起
     * @param periodEnd   周期止
     * @param currency    币种
     * @param netMinor    净额（分）
     * @return 冻结的结算单
     */
    @Transactional
    public SettlementStatement freeze(String freezeKey, String merchantNo, LocalDate periodStart,
                                      LocalDate periodEnd, String currency, long netMinor) {
        // 幂等键编码进结算单号前缀的一部分：用冻结键反查，避免重复落单
        List<SettlementStatement> all = statements.listRecent(1000);
        for (SettlementStatement s : all) {
            if (s.getStatementNo() != null && s.getStatementNo().startsWith("ST-" + freezeKey + "-")) {
                return s;
            }
        }
        SettlementStatement s = new SettlementStatement();
        s.setStatementNo("ST-" + freezeKey + "-" + IdGen.next("STM"));
        s.setMerchantNo(merchantNo);
        s.setPeriodStart(periodStart);
        s.setPeriodEnd(periodEnd);
        s.setCurrency(currency);
        s.setNetMinor(netMinor);
        s.setStatus(SettlementStatement.GENERATED);
        statements.insert(s);
        return s;
    }

    /** 复核确认：GENERATED → CONFIRMED，已确认则幂等返回。 */
    @Transactional
    public SettlementStatement confirm(String statementNo) {
        SettlementStatement s = statements.findByStatementNo(statementNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "结算单不存在：" + statementNo));
        if (!SettlementStatement.CONFIRMED.equals(s.getStatus())) {
            s.setStatus(SettlementStatement.CONFIRMED);
            statements.updateById(s);
        }
        return s;
    }

    /** 某商户的冻结结算单。 */
    public List<SettlementStatement> ofMerchant(String merchantNo) {
        return statements.findByMerchantNo(merchantNo);
    }

    /** 最近结算单。 */
    public List<SettlementStatement> recent(int limit) {
        return statements.listRecent(Math.min(Math.max(limit, 1), 100));
    }
}
