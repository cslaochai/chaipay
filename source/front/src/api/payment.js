import request from './request'

export default {
  list: (params) => request.get('/payments', { params }),
  detail: (intentNo) => request.get(`/payments/${intentNo}`),
  anomalies: (hours) => request.get('/payments/anomalies', { params: { hours } }),
  capture: (intentNo) => request.post(`/payments/${intentNo}/capture`, {}),
  cancel: (intentNo) => request.post(`/payments/${intentNo}/cancel`, {}),
  refund: (intentNo, body) => request.post(`/payments/${intentNo}/refund`, body),
  retry: (intentNo, strategy) => request.post(`/payments/${intentNo}/retry`, { strategy }),
  /** 3DS 口令回填：收银台拿到持卡人 OTP 后调它，用原授权号完成挑战 */
  complete3ds: (intentNo, otp) => request.post(`/payments/${intentNo}/3ds/complete`, { otp }),
  resolveUnknown: (intentNo) => request.post(`/payments/${intentNo}/resolve-unknown`, {})
}
