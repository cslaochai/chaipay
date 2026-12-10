import request from './request'

export default {
  tasks: (params) => request.get('/notify/tasks', { params }),
  retryTask: (id) => request.post(`/notify/tasks/${id}/retry`, {}),
  outbox: (params) => request.get('/notify/outbox', { params }),
  retryOutbox: (eventId) => request.post(`/notify/outbox/${eventId}/retry`, {}),
  idem: (params) => request.get('/idem/records', { params })
}
