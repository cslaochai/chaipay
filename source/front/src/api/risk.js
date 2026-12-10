import request from './request'

export default {
  events: (params) => request.get('/risk/events', { params }),
  summary: () => request.get('/risk/summary')
}
