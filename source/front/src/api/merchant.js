import request from './request'

export default {
  list: () => request.get('/merchants'),
  detail: (merchantNo) => request.get(`/merchants/${merchantNo}`),
  create: (body) => request.post('/merchants', body),
  updateStatus: (merchantNo, status) =>
    request.patch(`/merchants/${merchantNo}/status`, null, { params: { status } }),
  updateFee: (merchantNo, feeRateBps, fixedFeeMinor) =>
    request.patch(`/merchants/${merchantNo}/fee`, null, { params: { feeRateBps, fixedFeeMinor } })
}
