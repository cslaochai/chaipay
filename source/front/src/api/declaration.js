import request from './request'

export default {
  list: (limit = 50) => request.get('/declarations', { params: { limit } }),
  page: (params) => request.get('/declarations/page', { params }),
  pending: (limit = 50) => request.get('/declarations/pending', { params: { limit } }),
  submit: (declarationNo) => request.post(`/declarations/${declarationNo}/submit`),
  accept: (declarationNo) => request.post(`/declarations/${declarationNo}/accept`)
}