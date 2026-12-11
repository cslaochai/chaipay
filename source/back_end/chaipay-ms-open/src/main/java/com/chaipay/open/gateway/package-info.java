/**
 * 开放平台网关：商户服务器调用我们的入口，全部挂在 /openapi 下。
 *
 * <p>这一层的特征是不走运营台那套鉴权：没有 JWT、没有权限点，靠应用私钥 RSA2 签名 +
 * 商户号自证身份。响应也不包 ApiResult，按开放平台协议回 form/JSON 与 40004 这类错误码。
 *
 * <p>只负责验签、参数转换和转发；真正的记账、退款、对账在 wallet 包里。
 */
package com.chaipay.open.gateway;
