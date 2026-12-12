import { reactive } from 'vue'
import request from '@/api/request'

const TOKEN_KEY = 'chaipay.token'
const USER_KEY = 'chaipay.user'

export const auth = reactive({
  token: localStorage.getItem(TOKEN_KEY) || '',
  user: JSON.parse(localStorage.getItem(USER_KEY) || 'null'),
  roles: [],
  permissions: [],
  menus: [],
  loaded: false
})

/** 角色编码与 HIS 一致用数字编号：10001 平台管理员（内置角色，权限由铺底清单固定） */
export const SUPER_ADMIN_CODE = '10001'

/**
 * 只认权限码，不给 10001 开角色后门。
 * 平台管理员手里是一份「全量查看 + 用户/角色维护」的固定清单，业务写动作（请款、跑批、审批、
 * 凭证轮换）一个都没有；按钮和后端 @PreAuthorize 走同一套权限码，两边口径一致。
 */
export function hasPerm(code) {
  if (!code) return true
  const codes = Array.isArray(code) ? code : [code]
  return codes.some(c => auth.permissions.includes(c))
}

export function roleNames() {
  return (auth.user?.roleNames || []).join(' / ')
}

/** 登录后落点：取菜单里第一个有权限的页面，避免角色没有看板权限时来回跳 */
export function landingPath() {
  for (const group of auth.menus || []) {
    const item = (group.children || []).find(i => i.path)
    if (item) return item.path
  }
  return '/dashboard'
}

export async function login(payload) {
  const data = await request.post('/auth/login', payload)
  auth.token = data.token
  auth.user = data.user
  auth.roles = data.roles || []
  auth.permissions = data.permissions || []
  localStorage.setItem(TOKEN_KEY, data.token)
  localStorage.setItem(USER_KEY, JSON.stringify(data.user))
  await loadMenus()
  auth.loaded = true
  return data
}

export async function loadProfile() {
  const info = await request.get('/auth/info')
  auth.user = info.user
  auth.roles = info.roles || []
  auth.permissions = info.permissions || []
  localStorage.setItem(USER_KEY, JSON.stringify(info.user))
  await loadMenus()
  auth.loaded = true
}

async function loadMenus() {
  auth.menus = await request.get('/auth/menus')
}

export async function logout() {
  try {
    await request.post('/auth/logout')
  } catch {
    // 退出接口失败也要清本地态，不然会卡在过期令牌上
  }
  clearAuth()
}

export function clearAuth() {
  auth.token = ''
  auth.user = null
  auth.roles = []
  auth.permissions = []
  auth.menus = []
  auth.loaded = false
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

export function currentToken() {
  return auth.token || localStorage.getItem(TOKEN_KEY) || ''
}
