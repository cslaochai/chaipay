import request from './request'

export default {
  list: (params) => request.get('/payments', { params }),
  detail: (intentNo) => request.get(`/payments/${intentNo}`),
  anomalies: (hours) => request.get('/payments/anomalies', { params: { hours } }),
  create: (body, idempotencyKey) =>
    request.post('/payments', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : {}),
  capture: (intentNo) => request.post(`/payments/${intentNo}/capture`, {}),
  cancel: (intentNo) => request.post(`/payments/${intentNo}/cancel`, {}),
  refund: (intentNo, body) => request.post(`/payments/${intentNo}/refund`, body),
  retry: (intentNo, strategy) => request.post(`/payments/${intentNo}/retry`, { strategy }),
  resolveUnknown: (intentNo) => request.post(`/payments/${intentNo}/resolve-unknown`, {})
}
