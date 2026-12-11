import request from './request'

export default {
  logs(params) {
    return request.get('/audit/logs', { params })
  }
}
