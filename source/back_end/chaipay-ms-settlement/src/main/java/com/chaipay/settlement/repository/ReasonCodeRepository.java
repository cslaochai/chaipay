package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.ReasonCode;

import java.util.List;
import java.util.Optional;

/** 差错码仓储。 */
public interface ReasonCodeRepository extends BaseRepository<ReasonCode> {

    /** 按来源 + 原始码查，翻译时用。 */
    default Optional<ReasonCode> findBySourceAndSourceCode(String source, String sourceCode) {
        return Optional.ofNullable(selectOne(Wrappers.<ReasonCode>lambdaQuery()
                .eq(ReasonCode::getSource, source)
                .eq(ReasonCode::getSourceCode, sourceCode)
                .eq(ReasonCode::getActive, true)
                .last("LIMIT 1")));
    }

    /** 按码域列出，前端下拉与字典页用。 */
    default List<ReasonCode> listByScope(String scope) {
        return selectList(Wrappers.<ReasonCode>lambdaQuery()
                .eq(scope != null && !scope.isBlank(), ReasonCode::getScope, scope)
                .orderByAsc(ReasonCode::getScope)
                .orderByAsc(ReasonCode::getSource)
                .orderByAsc(ReasonCode::getSourceCode));
    }
}