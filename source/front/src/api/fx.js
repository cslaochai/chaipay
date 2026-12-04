import request from './request'

export default {
  quote: (body) => request.post('/fx/quotes', body),
  convert: (quoteNo, amountMinor) => request.get('/fx/convert', { params: { quoteNo, amountMinor } })
}
