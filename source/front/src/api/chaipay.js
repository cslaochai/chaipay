import request from './request'

/**
 * chaipay 产品接口。注意 /openapi/chaipay 那一组不是本平台的接口，
 * 是「平台网关」的接口，前端只在收银台确认付款时直接调它（fastpay），别的都走后端。
 */
export default {
  /** 运营代客下单，必须带人工原因，后端记审计 */
  precreate: (body, reason) => request.post('/chaipay/precreate', body, { headers: { 'X-Ops-Reason': reason } }),
  trades: (limit = 50) => request.get('/chaipay/trades', { params: { limit } }),
  detail: (intentNo) => request.get(`/chaipay/${intentNo}`),
  query: (intentNo) => request.get(`/chaipay/${intentNo}/query`),
  close: (intentNo) => request.post(`/chaipay/${intentNo}/close`, {}),
  refund: (intentNo, body) => request.post(`/chaipay/${intentNo}/refund`, body),
  bill: (date) => request.get('/chaipay/bill', { params: { date } })
}
