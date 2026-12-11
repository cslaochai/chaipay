package com.chaipay.settlement.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chaipay.settlement.entity.SettlementHold;

/**
 * 结算暂扣 Mapper：单表增查走 BaseMapper，条件用 LambdaQueryWrapper 在 Service 里拼。
 */
public interface SettlementHoldMapper extends BaseMapper<SettlementHold> {
}
