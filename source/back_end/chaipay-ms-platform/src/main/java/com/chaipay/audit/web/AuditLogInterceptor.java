package com.chaipay.audit.web;

import com.chaipay.audit.entity.AuditLog;
import com.chaipay.audit.service.AuditLogService;
import com.chaipay.auth.security.LoginUser;
import com.chaipay.common.util.IdGen;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

/**
 * 操作审计拦截器：只认写操作，GET 不记，避免查询把日志表刷满。
 *
 * <p>模块与动作从路径推出来：/api/settlements/reserves/HLD-xxx/release 记为
 * SETTLEMENT / RELEASE / HLD-xxx；识别不到动作就按 HTTP 方法落 CREATE / UPDATE / DELETE。
 * 请求参数与请求体会脱敏后截断进摘要，密码类字段一律打码。
 */
@Component
public class AuditLogInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuditLogInterceptor.class);

    /** 摘要最大长度，与表字段一致 */
    private static final int DIGEST_MAX = 500;

    /** 请求体缓存上限，超过就不读，防止大文件占内存 */
    private static final int BODY_MAX = 8192;

    /** 路径末段是动词时，直接当动作，比 HTTP 方法准 */
    private static final Map<String, String> VERBS = Map.ofEntries(
            Map.entry("run", "RUN"), Map.entry("execute", "RUN"),
            Map.entry("accrue", "ACCRUE"), Map.entry("release", "RELEASE"),
            Map.entry("release-due", "RELEASE_DUE"),
            Map.entry("toggle", "TOGGLE"), Map.entry("approve", "APPROVE"),
            Map.entry("reject", "REJECT"), Map.entry("submit", "SUBMIT"),
            Map.entry("close", "CLOSE"), Map.entry("retry", "RETRY"),
            Map.entry("complete", "COMPLETE"), Map.entry("cancel", "CANCEL"),
            Map.entry("confirm", "CONFIRM"), Map.entry("confirm-3ds", "CONFIRM_3DS"),
            Map.entry("handle", "HANDLE"),
            Map.entry("freeze", "FREEZE"), Map.entry("unfreeze", "UNFREEZE"),
            Map.entry("payout", "PAYOUT"), Map.entry("generate", "GENERATE"),
            Map.entry("rotate", "ROTATE"), Map.entry("resolve", "RESOLVE"),
            Map.entry("resolve-unknown", "RESOLVE_UNKNOWN"),
            Map.entry("test", "TEST"), Map.entry("sync", "SYNC"),
            // 资金与状态类动作：漏了会被记成「新增」，按动作检索就失真
            Map.entry("capture", "CAPTURE"), Map.entry("refund", "REFUND"),
            Map.entry("pay", "PAY"), Map.entry("debit", "DEBIT"),
            Map.entry("fail", "FAIL"), Map.entry("return", "RETURN"),
            Map.entry("settle", "SETTLE"), Map.entry("processing", "PROCESSING"),
            Map.entry("accept", "ACCEPT"), Map.entry("evidence", "EVIDENCE"),
            Map.entry("reserve", "RESERVE"), Map.entry("circuit", "CIRCUIT"),
            Map.entry("precreate", "PRECREATE"),
            Map.entry("reset-password", "RESET_PASSWORD"),
            Map.entry("change-password", "CHANGE_PASSWORD"),
            Map.entry("rate-changes", "RATE_CHANGE"),
            Map.entry("status", "STATUS"), Map.entry("quotes", "QUOTE"),
            Map.entry("schedules", "SCHEDULE"), Map.entry("permissions", "GRANT"));

    /** 业务单号常见前缀，命中就当作对象编号 */
    private static final Set<String> NO_PREFIX = Set.of(
            "PAY", "CHP", "ATT", "RFN", "ENT", "TXN", "MER", "FXQ", "RCN",
            "DSP", "PYO", "ACC", "ATX", "WDR", "RCH", "EVT", "HLD", "HRL",
            "RPT", "RRL", "TKT", "AUD");

    /** 摘要把这些字段打码 */
    private static final Set<String> SECRET_KEYS = Set.of(
            "password", "oldpassword", "newpassword", "pwd", "secret", "token", "privatekey");

    private final AuditLogService auditLogService;

    /**
     * 拦截器注册在 WebConfig，这里只声明依赖。
     *
     * @param auditLogService 审计写入服务
     */
    public AuditLogInterceptor(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /**
     * 请求处理完成后记一条，异常也算一条 FAILED。
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        try {
            if (!isAudited(request)) {
                return;
            }
            auditLogService.record(build(request, response, ex));
        } catch (RuntimeException e) {
            log.warn("audit intercept failed uri={} cause={}", request.getRequestURI(), e.toString());
        }
    }

    /* ---------------- 组装 ---------------- */

    private AuditLog build(HttpServletRequest request, HttpServletResponse response, Exception ex) {
        String[] segments = segments(request.getRequestURI());
        String targetType = segments.length > 1 ? singular(segments[1]) : "SYSTEM";
        String action = action(request.getMethod(), segments);

        AuditLog entry = new AuditLog();
        entry.setLogNo(IdGen.next("AUD"));
        entry.setModule(targetType);
        entry.setAction(action);
        entry.setTargetType(targetType);
        entry.setTargetNo(targetNo(request, segments));
        entry.setAfterDigest(digest(request));
        entry.setClientIp(clientIp(request));
        entry.setResult(ex == null && response.getStatus() < 400 ? "SUCCESS" : "FAILED");

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser user) {
            entry.setOperator(user.getUsername());
            entry.setOperatorRole(user.getRoles().isEmpty() ? null : user.getRoles().getFirst());
        } else {
            entry.setOperator(auth == null ? "anonymous" : auth.getName());
        }
        return entry;
    }

    /** 只审 /api 下的写操作，登录与渠道回调排除 */
    private boolean isAudited(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod()) && !"PUT".equals(request.getMethod())
                && !"PATCH".equals(request.getMethod()) && !"DELETE".equals(request.getMethod())) {
            return false;
        }
        String uri = request.getRequestURI();
        if (!uri.startsWith("/api/")) {
            return false;
        }
        // 登录日志自己记；/api/chaipay/notify 是渠道服务器推送，不是运营操作，
        // 每笔支付一条会把审计表刷成回调流水
        return !uri.startsWith("/api/auth/") && !uri.equals("/api/chaipay/notify");
    }

    private String[] segments(String uri) {
        String trimmed = uri.replaceFirst("^/+", "").replaceFirst("/+$", "");
        return trimmed.isEmpty() ? new String[0] : trimmed.split("/+");
    }

    /** 路径末段是动词用动词，否则按 HTTP 方法 */
    private String action(String method, String[] segments) {
        if (segments.length > 2) {
            String last = segments[segments.length - 1].toLowerCase();
            String verb = VERBS.get(last);
            if (verb != null) {
                return verb;
            }
        }
        return switch (method) {
            case "POST" -> "CREATE";
            case "PUT", "PATCH" -> "UPDATE";
            case "DELETE" -> "DELETE";
            default -> method;
        };
    }

    /** 对象编号：先看 query 里的 *No / no，再看路径里像单号的那段 */
    private String targetNo(HttpServletRequest request, String[] segments) {
        for (String key : new String[]{"merchantNo", "batchNo", "payoutNo", "ruleNo", "holdNo",
                "instanceNo", "templateNo", "intentNo", "refundNo", "disputeNo", "channelCode", "no"}) {
            String value = request.getParameter(key);
            if (value != null && !value.isBlank()) {
                return cut(value.trim(), 64);
            }
        }
        for (int i = segments.length - 1; i >= 2; i--) {
            String seg = segments[i];
            int dash = seg.indexOf('-');
            if (dash > 1 && NO_PREFIX.contains(seg.substring(0, dash).toUpperCase())) {
                return cut(seg, 64);
            }
        }
        return cut(request.getRequestURI(), 64);
    }

    /** 摘要：人工原因、query、脱敏 body 依次拼，截断到表字段长度 */
    private String digest(HttpServletRequest request) {
        StringBuilder sb = new StringBuilder();
        // 运营写操作要求带原因时，原因是取证的关键，必须跟操作一起落库
        String reason = request.getHeader("X-Ops-Reason");
        if (reason != null && !reason.isBlank()) {
            sb.append("reason=").append(mask(reason.trim()));
        }
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append("query=").append(mask(query));
        }
        String body = body(request);
        if (body != null && !body.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append("body=").append(mask(body));
        }
        return sb.isEmpty() ? null : cut(sb.toString(), DIGEST_MAX);
    }

    private String body(HttpServletRequest request) {
        if (!(request instanceof ContentCachingRequestWrapper wrapper)) {
            return null;
        }
        byte[] bytes = wrapper.getContentAsByteArray();
        if (bytes.length == 0) {
            return null;
        }
        return new String(bytes, 0, Math.min(bytes.length, BODY_MAX), StandardCharsets.UTF_8);
    }

    /** 敏感字段打码：xxx=value 与 "xxx":"value" 两种写法都覆盖 */
    private String mask(String raw) {
        String result = raw;
        for (String key : SECRET_KEYS) {
            result = result.replaceAll("(?i)(" + key + "\"?\\s*[=:]\\s*\"?)[^\",}&]*", "$1***");
        }
        return result;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return cut(forwarded.split(",")[0].trim(), 64);
        }
        return cut(request.getRemoteAddr(), 64);
    }

    /** 复数转单数：merchants → MERCHANT，settlements → SETTLEMENT */
    private String singular(String segment) {
        String upper = segment.toUpperCase();
        return upper.endsWith("S") && upper.length() > 3 ? upper.substring(0, upper.length() - 1) : upper;
    }

    private String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
