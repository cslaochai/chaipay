package com.chaipay.merchant.service;

import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.repository.MerchantRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商户服务：进件、状态变更、费率调整，以及收单前的前置校验。
 */
@Service
public class MerchantService {

    private final MerchantRepository repository;

    public MerchantService(MerchantRepository repository) {
        this.repository = repository;
    }

    /**
     * 商户进件：生成商户号并落库，初始状态一律 ACTIVE。
     *
     * @param cmd 进件参数
     * @return 新建的商户
     */
    @Transactional
    public Merchant onboard(MerchantService.CreateMerchantCommand cmd) {
        Merchant m = new Merchant();
        m.setMerchantNo(IdGen.next("MER"));
        m.setName(cmd.name());
        m.setCountry(cmd.country().toUpperCase());
        m.setSettlementCurrency(cmd.settlementCurrency().toUpperCase());
        m.setMcc(cmd.mcc());
        m.setFeeRateBps(cmd.feeRateBps());
        m.setFixedFeeMinor(cmd.fixedFeeMinor());
        m.setRiskLevel(cmd.riskLevel() == null ? "NORMAL" : cmd.riskLevel().toUpperCase());
        m.setStatus("ACTIVE");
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
        if (!"ACTIVE".equals(merchant.getStatus())) {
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
        String target = status == null ? "" : status.trim().toUpperCase();
        if (!java.util.Set.of("ACTIVE", "SUSPENDED", "CLOSED").contains(target)) {
            throw new BizException("非法状态：" + status + "（仅 ACTIVE / SUSPENDED / CLOSED）");
        }
        merchant.setStatus(target);
        return repository.save(merchant);
    }

    /**
     * 调整商户费率：万分比 + 固定手续费，两个都动，避免只改一半。
     *
     * @param merchantNo    商户号
     * @param feeRateBps    手续费万分比，0~10000
     * @param fixedFeeMinor 每笔固定手续费，结算币种最小单位
     * @return 更新后的商户
     */
    @Transactional
    public Merchant updateFee(String merchantNo, int feeRateBps, long fixedFeeMinor) {
        if (feeRateBps < 0 || feeRateBps > 10000) {
            throw new BizException("费率必须在 0~10000 bps（即 0~100%）之间");
        }
        if (fixedFeeMinor < 0) {
            throw new BizException("固定手续费不能为负数");
        }
        Merchant merchant = require(merchantNo);
        merchant.setFeeRateBps(feeRateBps);
        merchant.setFixedFeeMinor(fixedFeeMinor);
        return repository.save(merchant);
    }

    /** 商户列表，新进件的排前面。 */
    public List<Merchant> list() {
        return repository.findAllByOrderByIdDesc();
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