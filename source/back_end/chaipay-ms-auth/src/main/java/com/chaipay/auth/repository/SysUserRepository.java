package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysUser;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 后台用户仓储：按账号查用户，登录鉴权与用户管理共用。
 */
public interface SysUserRepository extends BaseRepository<SysUser> {

    /** 按登录账号查询。 */
    default Optional<SysUser> findByUsername(String username) {
        return Optional.ofNullable(selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)));
    }

    /** 账号是否已被占用。 */
    default boolean existsByUsername(String username) {
        Long total = selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        return total != null && total > 0;
    }

    /** 全部账号，新账号在前。 */
    default List<SysUser> findAllByOrderByCreatedAtDesc() {
        return selectList(Wrappers.<SysUser>lambdaQuery().orderByDesc(SysUser::getCreatedAt));
    }

    /** 按归属主体查账号：商户端子账号列表用。 */
    default List<SysUser> findBySubjectTypeAndSubjectNoOrderByCreatedAtAsc(Enums.SubjectType subjectType,
                                                                         String subjectNo) {
        return selectList(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getSubjectType, subjectType)
                .eq(SysUser::getSubjectNo, subjectNo)
                .orderByAsc(SysUser::getCreatedAt));
    }
}
