package com.chaipay.dispute.service;

/**
 * 银行拒付单号互通：{@code dispute} 表暂无独立外部单号列（避免本轮执行 DDL），
 * 用 {@code note} 的结构化前缀承载银行单号，实现「银行拒付单号在平台可查且状态一致」。
 *
 * <p>note 格式：{@code BANK_REF:<银行单号>|<业务备注>}。前缀固定在最前，
 * 后续举证说明、裁决备注一律经 {@link #merge} 追加，绝不覆盖，避免单号丢失。
 * 生产环境应改回独立列 {@code bank_chargeback_no} 并加唯一索引，此处仅作不改表演示口径。
 */
public final class DisputeBankRef {

    private static final String PREFIX = "BANK_REF:";
    private static final String SEP = "|";

    private DisputeBankRef() {
    }

    /** 构造带银行单号的 note；bankRefNo 为空时返回纯备注。 */
    public static String encode(String bankRefNo, String note) {
        String body = note == null ? "" : note;
        if (bankRefNo == null || bankRefNo.isBlank()) {
            return body;
        }
        return PREFIX + bankRefNo.trim() + SEP + body;
    }

    /** 从 note 提取银行单号，无前缀返回 null。 */
    public static String extract(String note) {
        if (note == null || !note.startsWith(PREFIX)) {
            return null;
        }
        int end = note.indexOf(SEP, PREFIX.length());
        String ref = end < 0 ? note.substring(PREFIX.length()) : note.substring(PREFIX.length(), end);
        return ref.isBlank() ? null : ref;
    }

    /** 取 note 里的业务备注部分（去掉银行单号前缀）。 */
    public static String body(String note) {
        if (note == null) {
            return "";
        }
        if (!note.startsWith(PREFIX)) {
            return note;
        }
        int end = note.indexOf(SEP, PREFIX.length());
        return end < 0 ? "" : note.substring(end + SEP.length());
    }

    /**
     * 在保留银行单号前缀的前提下追加/替换业务备注。
     *
     * @param existing 现有 note（可能含前缀）
     * @param note     新备注，空表示只保留前缀
     * @return 合并后的 note
     */
    public static String merge(String existing, String note) {
        String ref = extract(existing);
        String addition = note == null ? "" : note;
        String oldBody = body(existing);
        String newBody = oldBody.isBlank() ? addition : oldBody + "；" + addition;
        if (newBody.endsWith("；")) {
            newBody = newBody.substring(0, newBody.length() - 1);
        }
        return encode(ref, newBody);
    }

    /** 生成 like 查询用的模式串。 */
    public static String likePattern(String bankRefNo) {
        return PREFIX + (bankRefNo == null ? "" : bankRefNo.trim()) + SEP + "%";
    }
}
