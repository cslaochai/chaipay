import request from './request'

export default {
  /** reveal=true 时让后端连验证码明文一起返回（仅演示环境生效），登录页据此自动填充 */
  captcha(reveal = false) {
    return request.get('/auth/captcha', { params: reveal ? { reveal: true } : undefined })
  },
  login(payload) {
    return request.post('/auth/login', payload)
  },
  info() {
    return request.get('/auth/info')
  },
  menus() {
    return request.get('/auth/menus')
  },
  logout() {
    return request.post('/auth/logout')
  },
  changePassword(payload) {
    return request.post('/auth/change-password', payload)
  }
}
