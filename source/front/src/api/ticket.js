import request from './request'

export default {
  list(params) {
    return request.get('/tickets', { params })
  },
  page(params) {
    return request.get('/tickets/page', { params })
  },
  detail(ticketNo) {
    return request.get(`/tickets/${ticketNo}`)
  },
  create(payload) {
    return request.post('/tickets', payload)
  },
  accept(ticketNo) {
    return request.post(`/tickets/${ticketNo}/accept`)
  },
  reply(ticketNo, content) {
    return request.post(`/tickets/${ticketNo}/messages`, { content })
  },
  resolve(ticketNo, remark) {
    return request.post(`/tickets/${ticketNo}/resolve`, { remark })
  },
  close(ticketNo) {
    return request.post(`/tickets/${ticketNo}/close`)
  }
}
