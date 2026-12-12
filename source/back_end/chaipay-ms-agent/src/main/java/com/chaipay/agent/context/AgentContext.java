package com.chaipay.agent.context;

import com.chaipay.auth.security.LoginUser;
import com.chaipay.common.exception.BizException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 代理控制台的当前主体。
 *
 * <p>代理号只从登录态里取，接口不接收 agentNo 参数。代理之间是竞争关系，
 * 若沿用运营台那种「按参数查」的写法，改一个 agentNo 就能看到别家发展了哪些商户、拿了多少分佣。
 */
public final class AgentContext {

    private AgentContext() {
    }

    /**
     * 当前登录主体。
     *
     * @return 登录用户；未登录抛 401
     */
    public static LoginUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        throw new BizException(HttpStatus.UNAUTHORIZED, "未登录");
    }

    /**
     * 当前代理号。
     *
     * @return 登录账号绑定的代理号
     */
    public static String agentNo() {
        LoginUser user = current();
        if (!"AGENT".equals(user.getSubjectType())
                || user.getSubjectNo() == null || user.getSubjectNo().isBlank()) {
            throw new BizException(HttpStatus.FORBIDDEN, "当前账号未绑定代理主体");
        }
        return user.getSubjectNo();
    }
}
