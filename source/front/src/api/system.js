import request from './request'

export default {
  users(keyword) {
    return request.get('/system/users', { params: { keyword } })
  },
  createUser(payload) {
    return request.post('/system/users', payload)
  },
  updateUser(id, payload) {
    return request.put(`/system/users/${id}`, payload)
  },
  updateUserStatus(id, status) {
    return request.patch(`/system/users/${id}/status`, { status })
  },
  resetPassword(id, password) {
    return request.post(`/system/users/${id}/reset-password`, { password })
  },
  roles() {
    return request.get('/system/roles')
  },
  permissions() {
    return request.get('/system/roles/permissions')
  },
  createRole(payload) {
    return request.post('/system/roles', payload)
  },
  updateRole(roleCode, payload) {
    return request.put(`/system/roles/${roleCode}`, payload)
  },
  saveRolePermissions(roleCode, permCodes) {
    return request.put(`/system/roles/${roleCode}/permissions`, { permCodes })
  },
  loginLogs(params) {
    return request.get('/system/login-logs', { params })
  },
  loginLogPage(params) {
    return request.get('/system/login-logs/page', { params })
  }
}
