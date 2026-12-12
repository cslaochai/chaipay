import request from './request'

export default {
  quote: (body) => request.post('/fx/quotes', body),
  convert: (quoteNo, amountMinor) => request.get('/fx/convert', { params: { quoteNo, amountMinor } }),
  deals: (limit = 20) => request.get('/fx/deals', { params: { limit } }),
  deal: (body) => request.post('/fx/deals', body),
  settle: (dealNo) => request.post(`/fx/deals/${dealNo}/settle`),
  positions: () => request.get('/fx/positions'),
  gainLoss: (limit = 20) => request.get('/fx/gain-loss', { params: { limit } }),
  rate: (base, quote) => request.get('/fx/rate', { params: { base, quote } })
}