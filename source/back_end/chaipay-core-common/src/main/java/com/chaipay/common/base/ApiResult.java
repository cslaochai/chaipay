package com.chaipay.common.base;

/**
 * 统一接口响应包装：业务码 + 提示语 + 数据体。
 *
 * <p>所有对外接口（含开放平台给商户的 API）都返回这一层，前端与商户 SDK 只需判断 code 是否为 200，
 * 不用再各自解析 HTTP 状态码与错误结构。失败时 code 与 HTTP 状态码保持一致。
 *
 * @param <T> 业务数据类型，通常为 VO；无返回数据的接口用 {@code Void}
 */
public record ApiResult<T>(int code, String message, T data) {

    /** 成功且带数据。 */
    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(200, "操作成功", data);
    }

    /** 成功但无数据体（如删除、状态变更）。 */
    public static ApiResult<Void> ok() {
        return new ApiResult<>(200, "操作成功", null);
    }

    /** 失败：仅由全局异常处理器与本类内部使用，业务代码请直接抛 {@code BizException}。 */
    public static <T> ApiResult<T> fail(int code, String message) {
        return new ApiResult<>(code, message, null);
    }
}