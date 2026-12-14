import request from './request'

/** 订阅代扣：套餐、签约（mandate）、扣款记录与手工跑批 */
export default {
  plans: (limit = 50) => request.get('/subscriptions/plans', { params: { limit } }),
  createPlan: (form) => request.post('/subscriptions/plans', null, { params: form }),
  mandates: (limit = 100) => request.get('/subscriptions/mandates', { params: { limit } }),
  subscribe: (form) => request.post('/subscriptions/mandates', null, { params: form }),
  changeMandate: (mandateNo, action) => request.post(`/subscriptions/mandates/${mandateNo}/${action}`),
  charges: (mandateNo, limit = 100) => request.get('/subscriptions/charges', { params: { mandateNo, limit } }),
  run: (limit = 100) => request.post('/subscriptions/run', null, { params: { limit } })
}