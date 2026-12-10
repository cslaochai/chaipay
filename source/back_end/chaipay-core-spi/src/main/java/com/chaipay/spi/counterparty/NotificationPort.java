package com.chaipay.spi.counterparty;

/**
 * 通知下发：短信、邮件、站内信，跨境场景按国家选通道与语言。
 */
public interface NotificationPort {

    /** 发一条通知，返回供应商消息号。 */
    String send(Message message);

    record Message(String channel, String to, String templateCode, String locale,
                   java.util.Map<String, String> vars) {
    }
}
