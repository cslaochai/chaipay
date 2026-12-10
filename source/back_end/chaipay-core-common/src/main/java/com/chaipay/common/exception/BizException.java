package com.chaipay.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务异常：可预期的失败（参数不合法、状态不允许、资源不存在等）。
 *
 * <p>抛出后由 {@link GlobalExceptionHandler} 统一转成 {@code ApiResult}，
 * 业务码直接取 HTTP 状态码，前端不需要维护第二套错误码表。
 */
public class BizException extends RuntimeException {

    /** 业务码，与 HTTP 状态码同值。 */
    private final int code;

    /** 响应对应的 HTTP 状态。 */
    private final HttpStatus status;

    /** 默认按 400 处理，用于纯业务校验失败的场景。 */
    public BizException(String message) {
        this(HttpStatus.BAD_REQUEST, message);
    }

    /** 指定 HTTP 状态，如 404 资源不存在、409 状态冲突、503 通道不可用。 */
    public BizException(HttpStatus status, String message) {
        super(message);
        this.status = status;
        this.code = status.value();
    }

    /** 业务码，等价于 {@code status.value()}。 */
    public int getCode() {
        return code;
    }

    /** 建议返回的 HTTP 状态。 */
    public HttpStatus getStatus() {
        return status;
    }
}