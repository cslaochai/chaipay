package com.chaipay.common.base;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

/**
 * 分页查询基类，口径对齐 HIS 的 PageParam：页码从 1 开始，每页默认 10 条、上限 200 条。
 * 各模块的查询 DTO 继承它，自己只声明业务过滤条件，不再各自传 limit。
 */
public class PageParam {

    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 外部入参允许的每页条数上限，防止前端传 100000 把库拖死 */
    public static final int MAX_PAGE_SIZE = 200;

    private int pageNum = 1;

    private int pageSize = DEFAULT_PAGE_SIZE;

    /** 页码小于 1 一律按第 1 页 */
    public int getPageNum() {
        return pageNum < 1 ? 1 : pageNum;
    }

    public void setPageNum(int pageNum) {
        this.pageNum = pageNum;
    }

    public int getPageSize() {
        if (pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    /**
     * 转 MyBatis-Plus 的分页对象（页码同样从 1 开始，不需要再减一）。
     *
     * @param <T> 实体类型
     */
    public <T> Page<T> toPage() {
        return new Page<>(getPageNum(), getPageSize());
    }
}