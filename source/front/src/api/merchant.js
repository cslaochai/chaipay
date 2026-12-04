import request from './request'

export default {
  list: () => request.get('/merchants')
}
