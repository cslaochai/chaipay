package com.chaipay.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chaipay.ledger.entity.LedgerAccount;

/**
 * 科目 Mapper：科目表只有单表增查，不需要自定义 SQL。
 */
public interface LedgerAccountMapper extends BaseMapper<LedgerAccount> {
}