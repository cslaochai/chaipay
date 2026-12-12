import axios from 'axios'
import { ElMessage } from 'element-plus'

/**
 * 统一请求出口。口径跟 HIS 前端一致：后端统一响应 {code,message,data}，200 才算成功，
 * 业务层拿到的直接是 data，不用每次再拆一层。
 */
const request = axios.create({
  baseURL: '/api',
  timeout: 30000,
  headers: { 'Content-Type': 'application/json' }
})

// 同文案节流：一次操作常并发多个请求，被同一原因挡下时会叠出多个相同弹框
let lastErrorMessage = ''
let lastErrorAt = 0
const ERROR_DEDUP_MS = 2000

function notifyError(message) {
  const text = message || '操作失败，请稍后重试'
  const now = Date.now()
  if (text === lastErrorMessage && now - lastErrorAt < ERROR_DEDUP_MS) return
  lastErrorMessage = text
  lastErrorAt = now
  ElMessage.error({ message: text, duration: 5000 })
}

function clearSession() {
  localStorage.removeItem('chaipay.token')
  localStorage.removeItem('chaipay.user')
}

function redirectToLogin() {
  if (window.location.hash.startsWith('#/login')) return
  const current = window.location.hash.replace(/^#/, '') || '/dashboard'
  clearSession()
  window.location.hash = `#/login?redirect=${encodeURIComponent(current)}`
  // 刷新一次清掉内存里的登录态，避免旧 token 把守卫又弹回业务页
  window.location.reload()
}

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('chaipay.token')
  if (token) {
    config.headers = config.headers || {}
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 200) return body.data
      if (body.code === 401) {
        redirectToLogin()
        const err = new Error(body.message || '登录已过期')
        err.code = 401
        return Promise.reject(err)
      }
      if (!response.config?.silent) notifyError(body.message)
      const err = new Error(body.message || '请求失败')
      err.code = body.code
      return Promise.reject(err)
    }
    return body
  },
  (error) => {
    if (error.code === 'ERR_CANCELED' || axios.isCancel?.(error)) return Promise.reject(error)
    const status = error.response?.status
    if (status === 401) {
      redirectToLogin()
      return Promise.reject(error)
    }
    if (!error.config?.silent) {
      const message = error.response?.data?.message
      notifyError(status === 403
        ? (message || '没有权限执行该操作')
        : (message || (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '网络异常，请检查连接')))
    }
    return Promise.reject(error)
  }
)

export default request
