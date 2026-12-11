package com.chaipay.settlement.seed;

import com.chaipay.common.enums.Enums;
import com.chaipay.common.util.IdGen;
import com.chaipay.settlement.entity.PayoutSchedule;
import com.chaipay.settlement.repository.PayoutScheduleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 结算政策铺底：没有政策就跑不了批，所以首次启动给一条 GLOBAL T+0。
 * 只补缺，不覆盖用户改过的政策。
 */
@Component
@Order(2)
public class SettlementSeedData implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SettlementSeedData.class);

    private final PayoutScheduleRepository schedules;

    public SettlementSeedData(PayoutScheduleRepository schedules) {
        this.schedules = schedules;
    }

    /**
     * 初始化默认的自动打款计划。
     */
    @Override
    public void run(String... args) {
        boolean exists = schedules.findByScopeAndStatusOrderByIdDesc(
                        Enums.ScheduleScope.GLOBAL, Enums.ScheduleStatus.ENABLED).stream()
                .anyMatch(s -> "*".equals(s.getCurrency()));
        if (exists) {
            return;
        }
        PayoutSchedule policy = new PayoutSchedule();
        policy.setScheduleNo(IdGen.next("SCH"));
        policy.setScope(Enums.ScheduleScope.GLOBAL);
        policy.setScopeRef(null);
        policy.setCycleType(Enums.SettleCycle.T0);
        policy.setCutoffTime("23:59:59");
        policy.setMinAmountMinor(0);
        policy.setCurrency("*");
        policy.setHolidayRule(Enums.HolidayRule.NEXT);
        policy.setStatus(Enums.ScheduleStatus.ENABLED);
        schedules.save(policy);
        log.info("settlement seed: default GLOBAL T+0 policy created");
    }
}
