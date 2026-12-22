package com.chaipay.fx.service;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.fx.entity.Declaration;
import com.chaipay.fx.repository.DeclarationRepository;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.fx.support.FxRateProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 涉外收付申报：跨境收款发生时逐笔生成申报单，再按批次报送。
 *
 * <p>为什么不做成「事后统计」：监管要求逐笔还原到交易编码，一旦漏报，
 * 补报的成本远高于当时多写一行记录。所以申报单在请款成功的那一刻就落库，
 * 状态停在 PENDING，等报送窗口再推出去。
 */
@Service
public class DeclarationService {

    private static final Logger log = LoggerFactory.getLogger(DeclarationService.class);

    /** 货物贸易出口收汇的交易编码，服务贸易按商户 MCC 另配，这里先落货贸默认值 */
    private static final String TRADE_CODE_GOODS = "121010";

    /** 平台代商户申报，商户无需自行去银行填单 */
    private static final String DECLARE_TYPE_AGENT = "AGENT";

    private final DeclarationRepository declarations;
    private final FxRateProvider rateProvider;

    public DeclarationService(DeclarationRepository declarations, FxRateProvider rateProvider) {
        this.declarations = declarations;
        this.rateProvider = rateProvider;
    }

    /**
     * 记一笔涉外收款申报。同一笔交易重复调用只生成一张申报单。
     *
     * @param merchantNo  商户号
     * @param merchantName 商户名称，作为收款人
     * @param refNo       关联单号（支付单号）
     * @param amountMinor 交易金额，最小单位
     * @param currency    交易币种
     * @param country     对方国家/地区
     * @return 申报单，已存在则返回原有那张
     */
    @Transactional
    public Declaration recordCollection(String merchantNo, String merchantName, String refNo,
                                        long amountMinor, String currency, String country) {
        Declaration probe = new Declaration();
        probe.setBizType(Enums.DeclarationBizType.COLLECTION);
        probe.setRefNo(refNo);
        Declaration existing = declarations.findByRef(probe).orElse(null);
        if (existing != null) {
            return existing;
        }

        String ccy = currency == null || currency.isBlank() ? "USD" : currency.toUpperCase();
        Declaration d = new Declaration();
        d.setDeclarationNo(IdGen.next("DEC"));
        d.setBizType(Enums.DeclarationBizType.COLLECTION);
        d.setRefType(Enums.DeclarationRefType.TRADE);
        d.setRefNo(refNo);
        d.setMerchantNo(merchantNo);
        d.setAmountMinor(amountMinor);
        d.setCurrency(ccy);
        d.setAmountUsdMinor(toUsdMinor(amountMinor, ccy));
        d.setTradeCode(TRADE_CODE_GOODS);
        d.setPayerName("境外持卡人");
        d.setPayeeName(merchantName);
        d.setCountryCode(country);
        d.setDeclareType(DECLARE_TYPE_AGENT);
        d.setStatus(Enums.DeclarationStatus.PENDING);
        Declaration saved = declarations.save(d);
        log.info("declaration created no={} ref={} amount={} {}", saved.getDeclarationNo(), refNo, amountMinor, ccy);
        return saved;
    }

    /**
     * 报送：推到外管/银行通道，拿回执。这里模拟通道受理结果。
     *
     * @param declarationNo 申报号
     * @return 报送后的申报单
     */
    @Transactional
    public Declaration submit(String declarationNo) {
        Declaration d = require(declarationNo);
        if (d.getStatus() == Enums.DeclarationStatus.SUBMITTED || d.getStatus() == Enums.DeclarationStatus.ACCEPTED) {
            return d;
        }
        d.setStatus(Enums.DeclarationStatus.SUBMITTED);
        d.setSubmittedAt(LocalDateTime.now());
        d.setBankRef(IdGen.next("DECR"));
        return declarations.save(d);
    }

    /**
     * 银行受理：拿到受理回执，申报闭环。
     *
     * @param declarationNo 申报号
     * @return 受理后的申报单
     */
    @Transactional
    public Declaration accept(String declarationNo) {
        Declaration d = require(declarationNo);
        if (d.getStatus() == Enums.DeclarationStatus.ACCEPTED) {
            return d;
        }
        if (d.getStatus() != Enums.DeclarationStatus.SUBMITTED) {
            throw new BizException(HttpStatus.CONFLICT, "只有已报送的申报单可以受理：" + declarationNo);
        }
        d.setStatus(Enums.DeclarationStatus.ACCEPTED);
        d.setAcceptedAt(LocalDateTime.now());
        return declarations.save(d);
    }

    /** 最近申报。 */
    public List<Declaration> recent(int limit) {
        return declarations.findRecent(limit);
    }

    /**
     * 申报列表分页：按状态筛选，总数由库统计。
     *
     * @param status   状态，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    public com.chaipay.common.base.PageResult<Declaration> page(String status, int pageNum, int pageSize) {
        Enums.DeclarationStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = Enums.DeclarationStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return new com.chaipay.common.base.PageResult<>(List.of(), 0, pageNum, pageSize, 0);
            }
        }
        int size = Math.max(1, Math.min(200, pageSize));
        int no = Math.max(1, pageNum);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Declaration> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(no, size);
        return com.chaipay.common.base.PageResult.of(declarations.page(parsed, page));
    }

    /** 待报送队列。 */
    public List<Declaration> pending(int limit) {
        return declarations.findByStatus(Enums.DeclarationStatus.PENDING, limit);
    }

    /**
     * 头部指标：各状态全量条数。
     *
     * @return 状态 -> 条数
     */
    public java.util.Map<String, Long> counts() {
        java.util.Map<String, Long> m = new java.util.LinkedHashMap<>();
        for (Enums.DeclarationStatus s : Enums.DeclarationStatus.values()) {
            m.put(s.name(), declarations.countByStatus(s));
        }
        return m;
    }

    /** 已报送待受理队列，银行回执回写用。 */
    public List<Declaration> submitted(int limit) {
        return declarations.findByStatus(Enums.DeclarationStatus.SUBMITTED, limit);
    }

    private Declaration require(String declarationNo) {
        return declarations.findByDeclarationNo(declarationNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "申报单不存在：" + declarationNo));
    }

    /** 折美元：监管报表以美元计价，非美元金额按当日中间价折算 */
    private long toUsdMinor(long amountMinor, String currency) {
        if ("USD".equals(currency)) {
            return amountMinor;
        }
        BigDecimal major = BigDecimal.valueOf(amountMinor).movePointLeft(CurrencyMeta.decimals(currency));
        BigDecimal usd = major.multiply(rateProvider.midRate(currency, "USD"));
        return CurrencyMeta.toMinor(usd, "USD");
    }
}