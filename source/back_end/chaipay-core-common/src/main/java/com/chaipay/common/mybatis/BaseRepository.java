package com.chaipay.common.mybatis;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import java.util.List;
import java.util.Optional;

/**
 * 仓储基接口：把原先 JPA 仓储的通用方法收敛成一层薄封装，业务侧的调用姿势保持不变。
 *
 * <p>主键统一走雪花号（{@code IdType.ASSIGN_ID}），insert 前由 MyBatis-Plus 取号，
 * 因此新增实体不需要自己设 id。
 *
 * @param <T> 实体类型
 */
public interface BaseRepository<T> extends BaseMapper<T> {

    /**
     * 对齐 JPA 的 save 语义：有主键当更新，无主键当新增，并返回实体本身。
     *
     * <p>JPA 靠一级缓存自动脏检查回写，MyBatis-Plus 没有这层，所以改动过的实体必须显式 save 一次。
     *
     * @param entity 待保存实体
     * @return 同一个实体，主键已回填
     */
    default T save(T entity) {
        TableInfo info = TableInfoHelper.getTableInfo(entity.getClass());
        Object id = info.getPropertyValue(entity, info.getKeyProperty());
        if (id == null) {
            insert(entity);
        } else {
            updateById(entity);
        }
        return entity;
    }

    /** 按主键查询，语义同 JPA 的 findById。 */
    default Optional<T> findById(Long id) {
        return Optional.ofNullable(selectById(id));
    }

    /** 全表查询，生产仅限于小体量字典表。 */
    default List<T> findAll() {
        return selectList(null);
    }

    /** 主键是否存在。 */
    default boolean existsById(Long id) {
        return selectById(id) != null;
    }

    /** 总行数。 */
    default long count() {
        Long total = selectCount(null);
        return total == null ? 0L : total;
    }

    /** 清空表，仅测试与仿真造数场景使用。 */
    default void deleteAll() {
        delete(null);
    }
}