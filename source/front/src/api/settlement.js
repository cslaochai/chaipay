import request from './request'

export default {
  list: () => request.get('/settlements'),
  run: () => request.post('/settlements/run', {}),
  items: (batchNo) => request.get(`/settlements/${batchNo}/items`),
  payables: () => request.get('/settlements/payables'),
  statements: () => request.get('/settlements/statements'),
  payouts: () => request.get('/settlements/payouts'),
  payout: (merchantNo, currency) =>
    request.post('/settlements/payout', null, { params: { merchantNo, currency } })
}
