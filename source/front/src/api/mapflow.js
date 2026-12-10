import request from './request'

/** 资金流向地图：全球跨境结算 + 国内支付流转链路 */
export default {
  global: () => request.get('/map/flow/global'),
  domestic: () => request.get('/map/flow/domestic')
}
