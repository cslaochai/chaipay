import request from './request'

export default {
  list: () => request.get('/recon'),
  run: () => request.post('/recon/run', {}),
  exceptions: () => request.get('/recon/exceptions'),
  resolve: (reconId, remark) => request.post(`/recon/${reconId}/resolve`, { remark })
}
