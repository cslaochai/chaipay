package com.chaipay.common.exception;

import com.chaipay.common.base.ApiResult;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * 全局异常兜底：把各类异常翻译成统一的 {@link ApiResult}，保证前端拿到的错误结构一致。
 *
 * <p>原则是「能定位到字段就告诉字段，定位不了才给通用提示」；未知异常统一 500，
 * 堆栈只落日志、不回传，避免泄露内部实现。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 业务异常：状态与业务码都由异常自身携带。 */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResult<Void>> handleBiz(BizException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ApiResult.fail(ex.getCode(), ex.getMessage()));
    }

    /** 请求体校验失败（@Valid @RequestBody）：把各字段的提示拼成一句话返回。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResult<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getDefaultMessage() == null || e.getDefaultMessage().isBlank()
                        ? "参数 " + e.getField() + " 不合法" : e.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(ApiResult.fail(400, detail));
    }

    /** 方法级校验（@RequestParam / @PathVariable 上的约束）。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResult<Void>> handleConstraint(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .filter(m -> m != null && !m.isBlank())
                .distinct()
                .collect(Collectors.joining("; "));
        if (detail.isEmpty()) {
            detail = "请求参数不合法";
        }
        return ResponseEntity.badRequest().body(ApiResult.fail(400, detail));
    }

    /** 缺少必填的查询参数。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResult<Void>> handleMissingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.badRequest().body(ApiResult.fail(400, "缺少必填参数：" + ex.getParameterName()));
    }

    /** 参数类型不匹配，例如把枚举传成了未知字符串。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResult<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(ApiResult.fail(400, "参数 " + ex.getName() + " 类型不正确"));
    }

    /** 请求体 JSON 无法解析（字段类型错、枚举值不存在等）。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResult<Void>> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(ApiResult.fail(400, "请求体格式不正确，请检查 JSON 结构与字段类型"));
    }

    /** 唯一约束冲突：通常是重复提交或并发写入同一业务单号。 */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResult<Void>> handleConflict(DataIntegrityViolationException ex) {
        log.warn("data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResult.fail(409, "唯一约束冲突，可能是重复请求或并发写入"));
    }

    /** 方法级权限拒绝：@PreAuthorize 不通过时落到这里，返回 403 而不是 500。 */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResult<Void>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("access denied: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResult.fail(403, "没有权限执行该操作"));
    }

    /** 其余未预期异常：落日志后返回 500。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<Void>> handleOther(Exception ex) {
        log.error("unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResult.fail(500, "系统异常：" + ex.getMessage()));
    }
}