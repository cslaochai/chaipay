import request from './request'

export default {
  overview: () => request.get('/dashboard/overview')
}
