package com.corridor.merchant;

import com.corridor.common.BizException;
import com.corridor.common.IdGen;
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

    public List<Merchant> list() {
        return repository.findAllByOrderByIdDesc();
    }

    public record CreateMerchantCommand(String name, String country, String settlementCurrency,
                                        String mcc, int feeRateBps, long fixedFeeMinor, String riskLevel) {
    }
}
