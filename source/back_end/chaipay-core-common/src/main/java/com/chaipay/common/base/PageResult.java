package com.chaipay.common.base;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * 分页出参。列表接口统一返回这一层，前端只认 list / total / pages。
 */
public record PageResult<T>(List<T> list, long total, int pageNum, int pageSize, int pages) {

    /**
     * 把 Spring Data 的分页对象转成前端使用的分页结构。
     */
    public static <T> PageResult<T> of(Page<T> page) {
        return new PageResult<>(page.getContent(), page.getTotalElements(),
                page.getNumber() + 1, page.getSize(), page.getTotalPages());
    }

    /** 实体分页 + 出参转换，避免在 Service 里先 map 一遍再构造 */
    public static <T, R> PageResult<R> of(Page<T> page, Function<T, R> mapper) {
        return new PageResult<>(page.getContent().stream().map(mapper).toList(),
                page.getTotalElements(), page.getNumber() + 1, page.getSize(), page.getTotalPages());
    }

    /**
     * 构造空分页结果，保持无数据时的返回结构一致。
     */
    public static <T> PageResult<T> empty(int pageNum, int pageSize) {
        return new PageResult<>(List.of(), 0, pageNum, pageSize, 0);
    }
}
