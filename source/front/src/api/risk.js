import request from './request'

export default {
  events: (params) => request.get('/risk/events', { params }),
  eventPage: (params) => request.get('/risk/events/page', { params }),
  summary: () => request.get('/risk/summary')
}
