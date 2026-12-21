import request from './request'

/**
 * 代理服务（运营视角）：跨代理看名下商户、分佣明细、结算单。
 * 与代理自助控制台 /agent/portal 分开，权限点对应侧栏三个菜单。
 */
export default {
  agents: () => request.get('/agent/admin/agents'),
  merchants: (params) => request.get('/agent/admin/merchants', { params }),
  commissions: (params) => request.get('/agent/admin/commissions', { params }),
  settles: (params) => request.get('/agent/admin/settles', { params })
}
