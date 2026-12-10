package com.chaipay.merchant;

import com.chaipay.common.BizException;
import com.chaipay.common.IdGen;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MerchantService {

    private final MerchantRepository repository;

    public MerchantService(MerchantRepository repository) {
        this.repository = repository;
    }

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

    public List<Merchant> list() {
        return repository.findAllByOrderByIdDesc();
    }

    public record CreateMerchantCommand(String name, String country, String settlementCurrency,
                                        String mcc, int feeRateBps, long fixedFeeMinor, String riskLevel) {
    }
}
