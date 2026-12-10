package com.chaipay.spi.counterparty;

/**
 * 文件存储：证照、合同、清算文件、对账文件、回单，按主体与日期分目录，出签名链接给前端。
 */
public interface ObjectStoragePort {

    /** 写入文件，返回可寻址的 key。 */
    String put(String bucket, String key, byte[] content, String contentType);

    /** 出带时效的访问链接。 */
    String signedUrl(String bucket, String key, int expireSeconds);
}
