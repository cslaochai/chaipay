import request from './request'

export default {
  tasks: (params) => request.get('/notify/tasks', { params }),
  taskPage: (params) => request.get('/notify/tasks/page', { params }),
  retryTask: (id) => request.post(`/notify/tasks/${id}/retry`, {}),
  outbox: (params) => request.get('/notify/outbox', { params }),
  outboxPage: (params) => request.get('/notify/outbox/page', { params }),
  retryOutbox: (eventId) => request.post(`/notify/outbox/${eventId}/retry`, {}),
  idem: (params) => request.get('/idem/records', { params }),
  idemPage: (params) => request.get('/idem/records/page', { params })
}
