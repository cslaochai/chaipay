import request from './request'

export default {
  providers: () => request.get('/apm/providers'),
  saveProvider: (body) => request.post('/apm/providers', body),
  methods: (currency) => request.get('/apm/methods', { params: { currency } }),
  saveMethod: (body) => request.post('/apm/methods', body),
  pixCharges: (limit = 50) => request.get('/apm/pix/charges', { params: { limit } }),
  createPix: (amountMinor, attemptNo) =>
    request.post('/apm/pix/charges', null, { params: { amountMinor, attemptNo } }),
  payPix: (chargeNo) => request.post(`/apm/pix/charges/${chargeNo}/pay`, {}),
  refundPix: (chargeNo) => request.post(`/apm/pix/charges/${chargeNo}/refund`, {}),
  mandates: (merchantNo) => request.get('/apm/mandates', { params: { merchantNo } }),
  createMandate: (params) => request.post('/apm/mandates', null, { params }),
  cancelMandate: (mandateNo) => request.post(`/apm/mandates/${mandateNo}/cancel`, {})
}