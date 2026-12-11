import request from './request'

export default {
  list(params) {
    return request.get('/merchant-applies', { params })
  },
  detail(applyNo) {
    return request.get(`/merchant-applies/${applyNo}`)
  },
  submit(payload) {
    return request.post('/merchant-applies', payload)
  },
  supplement(applyNo, payload) {
    return request.put(`/merchant-applies/${applyNo}`, payload)
  },
  review(applyNo, payload) {
    return request.post(`/merchant-applies/${applyNo}/review`, payload)
  }
}
