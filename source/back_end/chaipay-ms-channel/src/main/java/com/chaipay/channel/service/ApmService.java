package com.chaipay.channel.service;

import com.chaipay.channel.entity.ApmMethod;
import com.chaipay.channel.entity.ApmProvider;
import com.chaipay.channel.entity.PixCharge;
import com.chaipay.channel.entity.SepaMandate;
import com.chaipay.channel.repository.ApmMethodRepository;
import com.chaipay.channel.repository.ApmProviderRepository;
import com.chaipay.channel.repository.PixChargeRepository;
import com.chaipay.channel.repository.SepaMandateRepository;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 本地支付方式服务：PIX 收款单与 SEPA 授权的生命周期。
 *
 * <p>PIX 只有「待付 / 已付」，没有授权环节，所以不复用卡的 attempt 状态机；
 * SEPA 是「先授权、后扣款」，授权本身不动钱，扣款时才走清算。
 * 两种模式强行塞进一个状态机会把两边都做错，这里就分开。
 */
@Service
public class ApmService {

    /** PIX 二维码默认有效期：30 分钟，和巴西本地惯例一致。 */
    private static final int PIX_EXPIRE_MINUTES = 30;

    private final ApmProviderRepository providers;
    private final ApmMethodRepository methods;
    private final PixChargeRepository pixCharges;
    private final SepaMandateRepository mandates;

    public ApmService(ApmProviderRepository providers, ApmMethodRepository methods,
                      PixChargeRepository pixCharges, SepaMandateRepository mandates) {
        this.providers = providers;
        this.methods = methods;
        this.pixCharges = pixCharges;
        this.mandates = mandates;
    }

    // ------------------------------------------------------------ 提供方与方式

    /** 提供方列表。 */
    public List<ApmProvider> listProviders() {
        return providers.findAllOrdered();
    }

    /** 新建或更新提供方。 */
    @Transactional
    public ApmProvider saveProvider(ApmProvider provider) {
        if (provider.getProviderName() == null || provider.getProviderName().isBlank()) {
            throw new BizException("提供方名称不能为空");
        }
        if (provider.getProviderCode() == null || provider.getProviderCode().isBlank()) {
            provider.setProviderCode(IdGen.next("APP"));
        } else {
            providers.findByProviderCode(provider.getProviderCode()).ifPresent(old -> provider.setId(old.getId()));
        }
        if (provider.getStatus() == null) {
            provider.setStatus("ACTIVE");
        }
        return providers.save(provider);
    }

    /** 方式列表，可按币种过滤。 */
    public List<ApmMethod> listMethods(String currency) {
        return currency == null || currency.isBlank()
                ? methods.findAllOrdered() : methods.findActiveByCurrency(currency.toUpperCase());
    }

    /** 新建或更新方式。 */
    @Transactional
    public ApmMethod saveMethod(ApmMethod method) {
        if (method.getMethodName() == null || method.getMethodName().isBlank()) {
            throw new BizException("方式名称不能为空");
        }
        if (method.getProviderCode() != null
                && providers.findByProviderCode(method.getProviderCode()).isEmpty()) {
            throw new BizException("提供方不存在：" + method.getProviderCode());
        }
        if (method.getMethodCode() == null || method.getMethodCode().isBlank()) {
            method.setMethodCode(IdGen.next("APM"));
        } else {
            methods.findByMethodCode(method.getMethodCode()).ifPresent(old -> method.setId(old.getId()));
        }
        if (method.getStatus() == null) {
            method.setStatus("ACTIVE");
        }
        if (method.getMethodType() == null) {
            method.setMethodType("A2A");
        }
        return methods.save(method);
    }

    // ------------------------------------------------------------ PIX

    /**
     * 建一张 PIX 收款单：生成 txid 与 EMV 串，等买家扫码。
     *
     * @param amountMinor 金额（分）
     * @param attemptNo   支付尝试号，可空
     * @return 收款单
     */
    @Transactional
    public PixCharge createPixCharge(long amountMinor, String attemptNo) {
        if (amountMinor <= 0) {
            throw new BizException("PIX 收款金额必须大于 0");
        }
        PixCharge charge = new PixCharge();
        charge.setChargeNo(IdGen.next("PIX"));
        charge.setAttemptNo(attemptNo == null || attemptNo.isBlank() ? IdGen.next("ATT") : attemptNo);
        charge.setTxid(txid());
        charge.setAmountMinor(amountMinor);
        charge.setExpireAt(LocalDateTime.now().plusMinutes(PIX_EXPIRE_MINUTES));
        charge.setStatus("ACTIVE");
        // EMV 串按 BR Code 的字段顺序拼一个可读版本：载荷格式 + 商户 + 金额 + 附加数据
        charge.setQrCode("00020126" + "0014BR.GOV.BCB.PIX" + "0102" + charge.getTxid()
                + "52040000" + "5303986" + "54" + String.format("%02d", 6)
                + String.format("%.2f", amountMinor / 100.0) + "5802BR" + "6304CHPY");
        return pixCharges.save(charge);
    }

    /**
     * 买家付款成功：待付 → 已付。过期单不允许再付。
     *
     * @param chargeNo 收款单号
     * @return 收款单
     */
    @Transactional
    public PixCharge payPix(String chargeNo) {
        PixCharge charge = pixCharges.findByChargeNo(chargeNo)
                .orElseThrow(() -> new BizException("PIX 收款单不存在：" + chargeNo));
        if ("PAID".equals(charge.getStatus())) {
            return charge;
        }
        if (!"ACTIVE".equals(charge.getStatus())) {
            throw new BizException("收款单状态为 " + charge.getStatus() + "，不能付款");
        }
        if (charge.getExpireAt() != null && charge.getExpireAt().isBefore(LocalDateTime.now())) {
            charge.setStatus("EXPIRED");
            pixCharges.save(charge);
            throw new BizException("收款单已过期，请重新发起");
        }
        charge.setStatus("PAID");
        return pixCharges.save(charge);
    }

    /** PIX 退款：已付 → 已退。 */
    @Transactional
    public PixCharge refundPix(String chargeNo) {
        PixCharge charge = pixCharges.findByChargeNo(chargeNo)
                .orElseThrow(() -> new BizException("PIX 收款单不存在：" + chargeNo));
        if (!"PAID".equals(charge.getStatus())) {
            throw new BizException("只有已付的收款单能退，当前状态：" + charge.getStatus());
        }
        charge.setStatus("REFUNDED");
        return pixCharges.save(charge);
    }

    /** 最近收款单。 */
    public List<PixCharge> recentCharges(int limit) {
        return pixCharges.findRecent(Math.max(1, Math.min(200, limit)));
    }

    // ------------------------------------------------------------ SEPA

    /** 授权列表：给商户则看该商户，否则最近 200 条。 */
    public List<SepaMandate> listMandates(String merchantNo) {
        return merchantNo == null || merchantNo.isBlank()
                ? mandates.findRecent(200) : mandates.findByMerchantNo(merchantNo);
    }

    /**
     * 登记一份 SEPA 授权。
     *
     * @param merchantNo      商户号
     * @param debtorIbanMasked 付款人 IBAN（调用方需先脱敏）
     * @param umr             债权人标识
     * @param signedAt        签署日期，空取当天
     * @return 授权
     */
    @Transactional
    public SepaMandate createMandate(String merchantNo, String debtorIbanMasked, String umr, LocalDate signedAt) {
        if (merchantNo == null || merchantNo.isBlank()) {
            throw new BizException("商户号不能为空");
        }
        if (debtorIbanMasked == null || debtorIbanMasked.isBlank()) {
            throw new BizException("付款人 IBAN 不能为空");
        }
        SepaMandate mandate = new SepaMandate();
        mandate.setMandateNo(IdGen.next("MDT"));
        mandate.setMerchantNo(merchantNo);
        mandate.setDebtorIbanMasked(mask(debtorIbanMasked));
        mandate.setUmr(umr == null || umr.isBlank() ? "CHPY-" + merchantNo : umr);
        mandate.setSignedAt(signedAt == null ? LocalDate.now() : signedAt);
        mandate.setStatus("ACTIVE");
        return mandates.save(mandate);
    }

    /** 撤销授权：撤销后不能再发起直接借记。 */
    @Transactional
    public SepaMandate cancelMandate(String mandateNo) {
        SepaMandate mandate = mandates.findByMandateNo(mandateNo)
                .orElseThrow(() -> new BizException("授权不存在：" + mandateNo));
        if ("CANCELLED".equals(mandate.getStatus())) {
            return mandate;
        }
        mandate.setStatus("CANCELLED");
        return mandates.save(mandate);
    }

    // ------------------------------------------------------------ 内部

    /** txid：字母数字，长度控制在 32 位以内，满足 PIX 对 txid 的字符与长度限制。 */
    private String txid() {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss"));
        return "CHPY" + stamp + String.format("%04d", (int) (Math.random() * 10000));
    }

    /** IBAN 脱敏：只留前 4 后 4，中间用星号。 */
    private String mask(String iban) {
        String clean = iban.replaceAll("\\s", "");
        if (clean.length() <= 8) {
            return "****";
        }
        return clean.substring(0, 4) + "********" + clean.substring(clean.length() - 4);
    }
}