import request from './request'

export default {
  list: (params) => request.get('/payments', { params }),
  /** 交易分页：返回 { total, pageNum, pageSize, rows }，页码由后端切 */
  page: (params) => request.get('/payments/page', { params }),
  /** 日对账单：按币种汇总 + 商户前 50 + 当日明细 */
  bill: (date) => request.get('/payments/bill', { params: { date } }),
  detail: (intentNo) => request.get(`/payments/${intentNo}`),
  anomalies: (hours, type) => request.get('/payments/anomalies', { params: { hours, type } }),
  capture: (intentNo) => request.post(`/payments/${intentNo}/capture`, {}),
  cancel: (intentNo) => request.post(`/payments/${intentNo}/cancel`, {}),
  refund: (intentNo, body) => request.post(`/payments/${intentNo}/refund`, body),
  retry: (intentNo, strategy) => request.post(`/payments/${intentNo}/retry`, { strategy }),
  /** 3DS 口令回填：收银台拿到持卡人 OTP 后调它，用原授权号完成挑战 */
  complete3ds: (intentNo, otp) => request.post(`/payments/${intentNo}/3ds/complete`, { otp }),
  resolveUnknown: (intentNo) => request.post(`/payments/${intentNo}/resolve-unknown`, {})
}
