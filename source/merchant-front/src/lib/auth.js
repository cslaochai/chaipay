import { reactive } from 'vue'
import request from '@/api/request'
import { MCH_MENUS } from '@/lib/menus'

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

/** 角色编码与 HIS 一致用数字编号：10001 平台管理员（只读，不按角色放行） */
export const SUPER_ADMIN_CODE = '10001'

/**
 * 只认权限码，不再给 10001 开角色后门。
 * 平台管理员拿到的是一份只读权限清单，新增/修改/删除类按钮由权限码自然消失，
 * 后端 @PreAuthorize 同样按权限码判定，两边口径一致。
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

/** 菜单固定在前端常量里：商户端只有一套页面，不再每次登录都问后端要一份 sys_menu。 */
function loadMenus() {
  auth.menus = MCH_MENUS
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
