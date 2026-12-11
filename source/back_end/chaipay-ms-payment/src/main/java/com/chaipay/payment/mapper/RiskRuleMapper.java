package com.chaipay.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chaipay.payment.entity.RiskRule;

/**
 * 风控规则 Mapper：取「每规则最新版本」这类聚合在 Service 里用 wrapper 排序后取首条即可。
 */
public interface RiskRuleMapper extends BaseMapper<RiskRule> {
}
