import request from './request'

export default {
  /** 可用报表模板 */
  templates: () => request.get('/reports/templates'),
  /** 下载中心 */
  instances: () => request.get('/reports/instances'),
  /** 下载中心分页 */
  instancesPage: (params) => request.get('/reports/instances/page', { params }),
  /** 生成：templateNo / from / to */
  generate: (params) => request.post('/reports/generate', null, { params }),
  /** 下载 CSV，需带登录令牌，所以走 blob 而不是直接开新窗口 */
  download: (instanceNo) =>
    request.get(`/reports/instances/${instanceNo}/download`, { responseType: 'blob' })
}
