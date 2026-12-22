import request from './request'

export default {
  rules: (feeType) => request.get('/fee/rules', { params: { feeType } }),
  tiers: (ruleNo) => request.get(`/fee/rules/${ruleNo}/tiers`),
  saveRule: (body) => request.post('/fee/rules', body),
  toggle: (ruleNo) => request.post(`/fee/rules/${ruleNo}/toggle`, {}),
  quote: (body) => request.post('/fee/quote', body),
  details: (params) => request.get('/fee/details', { params }),
  detailsOfIntent: (intentNo) => request.get(`/fee/details/${intentNo}`),
  snapshots: (merchantNo) => request.get('/fee/snapshots', { params: { merchantNo } }),
  price: (intentNo) => request.post(`/fee/price/${intentNo}`, {}),
  bills: (merchantNo) => request.get('/fee/bills', { params: { merchantNo } }),
  billsPage: (params) => request.get('/fee/bills/page', { params }),
  generateBill: (merchantNo, from, to) => request.post('/fee/bills', null, { params: { merchantNo, from, to } })
}