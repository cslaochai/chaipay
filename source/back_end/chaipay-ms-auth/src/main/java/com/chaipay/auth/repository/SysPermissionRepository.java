package com.chaipay.auth.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.auth.entity.SysPermission;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;

/**
 * 权限点仓储：取全部权限点供角色授权勾选。
 */
public interface SysPermissionRepository extends BaseRepository<SysPermission> {

    /** 全部权限点，按排序号升序。 */
    default List<SysPermission> findAllByOrderBySortNoAsc() {
        return selectList(Wrappers.<SysPermission>lambdaQuery().orderByAsc(SysPermission::getSortNo));
    }
}
