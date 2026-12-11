package com.chaipay.portal;

import com.chaipay.auth.security.LoginUser;
import com.chaipay.common.exception.BizException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 商户控制台的当前主体。
 *
 * <p>商户号只从登录态里取，绝不允许前端通过参数指定。运营台的接口是「平台视角、可查任意商户」，
 * 商户端如果沿用同一套查询条件，改一个 merchantNo 就能看到别家的交易和余额。
 * 所以这一层是硬边界：控制器不接收 merchantNo，服务层也不信外部传入的商户号。
 */
public final class MchContext {

    private MchContext() {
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
     * 当前商户号。
     *
     * @return 登录账号绑定的商户号
     */
    public static String merchantNo() {
        LoginUser user = current();
        if (!"MERCHANT".equals(user.getSubjectType())
                || user.getSubjectNo() == null || user.getSubjectNo().isBlank()) {
            throw new BizException(HttpStatus.FORBIDDEN, "当前账号未绑定商户主体");
        }
        return user.getSubjectNo();
    }

    /**
     * 校验一笔数据确实属于当前商户，越权直接 403。
     *
     * @param ownerMerchantNo 数据上的商户号
     */
    public static void requireOwn(String ownerMerchantNo) {
        if (!merchantNo().equals(ownerMerchantNo)) {
            throw new BizException(HttpStatus.FORBIDDEN, "无权访问其他商户的数据");
        }
    }
}