package com.chaipay.common.base;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;
import java.util.function.Function;

/**
 * 分页出参。列表接口统一返回这一层，前端只认 list / total / pages。
 */
public record PageResult<T>(List<T> list, long total, int pageNum, int pageSize, int pages) {

    /**
     * 把 MyBatis-Plus 的分页对象转成前端使用的分页结构。
     *
     * @param page MyBatis-Plus 分页结果
     */
    public static <T> PageResult<T> of(IPage<T> page) {
        return new PageResult<>(page.getRecords(), page.getTotal(),
                (int) page.getCurrent(), (int) page.getSize(), (int) page.getPages());
    }

    /**
     * 实体分页 + 出参转换，避免在 Service 里先 map 一遍再构造。
     *
     * @param page   MyBatis-Plus 分页结果
     * @param mapper 实体到出参的转换函数
     */
    public static <T, R> PageResult<R> of(IPage<T> page, Function<T, R> mapper) {
        return new PageResult<>(page.getRecords().stream().map(mapper).toList(),
                page.getTotal(), (int) page.getCurrent(), (int) page.getSize(), (int) page.getPages());
    }
}