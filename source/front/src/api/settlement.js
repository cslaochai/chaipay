import request from './request'

export default {
  list: () => request.get('/settlements'),
  run: () => request.post('/settlements/run', {}),
  items: (batchNo) => request.get(`/settlements/${batchNo}/items`)
}
