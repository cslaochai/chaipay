package com.chaipay.common.base;

import com.chaipay.common.exception.BizException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 列表查询的时间窗：按「哪天到哪天」表达，边界由服务端收口。
 *
 * <p>交易一天六万多笔、七天四十七万、三十天一百八十万，台账类页面必须带时间窗：
 * 起止日期缺省怎么补、单次能查多久、页码能翻多深，三条都在这里定，别各页面各写一套。
 * 前端日历只是入口，真正的上限认这里。
 */
public record DateWindow(LocalDate from, LocalDate to) {

    /** 单次最多查多少天。跨月对账分两次查，别一次拖三十天以上的区间。 */
    public static final int MAX_DAYS = 31;

    /**
     * 深翻页上限（行）。offset 到二十万要穿过二十万行才出结果，
     * 运营找单靠商户号、单号、时间，不靠一直点下一页。
     */
    public static final int MAX_OFFSET = 20_000;

    /**
     * 归一化起止日期：都给按区间，只给一头按单日，都不给按今天。
     *
     * @param from 起始日，可空
     * @param to   截止日，可空
     * @return 收口后的时间窗
     */
    public static DateWindow of(LocalDate from, LocalDate to) {
        LocalDate f = from;
        LocalDate t = to;
        if (f == null && t == null) {
            f = LocalDate.now();
            t = f;
        } else if (f == null) {
            f = t;
        } else if (t == null) {
            t = f;
        }
        if (t.isBefore(f)) {
            throw new BizException("截止日期不能早于起始日期");
        }
        if (ChronoUnit.DAYS.between(f, t) + 1 > MAX_DAYS) {
            throw new BizException("单次最多查 " + MAX_DAYS + " 天，请缩小范围或按单号定位");
        }
        return new DateWindow(f, t);
    }

    /** 起始时刻（含）。 */
    public LocalDateTime start() {
        return from.atStartOfDay();
    }

    /** 截止时刻（不含），即 to 的次日零点。 */
    public LocalDateTime end() {
        return to.plusDays(1).atStartOfDay();
    }

    /**
     * 深翻页保护：翻得太深直接回绝，别让一个请求在库里穿二十万行。
     *
     * @param pageNum  页码，从 1 起
     * @param pageSize 每页条数
     */
    public static void requireShallow(int pageNum, int pageSize) {
        long offset = (long) Math.max(pageNum, 1) * Math.max(pageSize, 1) - pageSize;
        if (offset > MAX_OFFSET) {
            throw new BizException("结果过多，请缩小时间范围或用商户号、单号定位");
        }
    }
}
