import request from './request'

export default {
  /** 调试台候选项：商户、币种、卡 BIN 样例、网关地址 */
  options: () => request.get('/dev/sandbox/options'),
  /** 以商户身份代签一笔跨境下单，走 /openapi 协议；错误交由页面展示不弹全局提示 */
  crossBorder: (body) => request.post('/dev/sandbox/crossborder', body, { silent: true })
}