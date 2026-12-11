package com.chaipay.support.dto;

/**
 * 新建工单表单。
 *
 * @param merchantNo 商户号，可空
 * @param category   分类：SETTLE / TRADE / TECH / COMPLIANCE
 * @param title      标题
 * @param priority   优先级：P1 / P2 / P3
 * @param content    首条描述
 */
public record TicketCreateDTO(String merchantNo, String category, String title,
                              String priority, String content) {
}
