import request from './request'

export default {
  list(params) {
    return request.get('/merchant-applies', { params })
  },
  /** 进件分页：返回 { list, total, pageNum, pageSize, pages } */
  page(params) {
    return request.get('/merchant-applies/page', { params })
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
