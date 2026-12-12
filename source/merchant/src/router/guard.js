import { ElMessage } from 'element-plus'
import { auth, clearAuth, currentToken, hasPerm, landingPath, loadProfile } from '@/lib/auth'

/**
 * 商户中心守卫：
 * 1. 未登录回登录页；
 * 2. 平台账号误入本站直接拒绝（这是两个产品，不靠隐藏菜单区分）；
 * 3. 已登录但菜单没加载时先拉一次 /auth/info + /auth/menus；
 * 4. 最后按 meta.perm 拦模块，真正的权限判定仍在后端。
 */
export default function guard(router) {
  router.beforeEach(async (to) => {
    const token = currentToken()

    if (to.meta?.public) {
      if (token && to.path === '/login') return landingPath()
      return true
    }

    if (!token) {
      return { path: '/login', query: { redirect: to.fullPath } }
    }

    if (!auth.loaded) {
      try {
        await loadProfile()
      } catch {
        clearAuth()
        return { path: '/login', query: { redirect: to.fullPath } }
      }
    }

    // 平台岗位不属于本站用户：清掉本地态，提示去运营台
    if (auth.user?.subjectType !== 'MERCHANT') {
      clearAuth()
      ElMessage.warning({ message: '这是商户中心，平台账号请从运营台登录', duration: 5000 })
      return { path: '/login' }
    }

    if (to.meta?.perm && !hasPerm(to.meta.perm)) {
      const fallback = landingPath()
      ElMessage.warning({ message: '当前账号没有该模块的访问权限', duration: 5000 })
      return fallback === to.path ? true : fallback
    }
    return true
  })

  router.afterEach(() => {
    document.querySelector('.main')?.scrollTo({ top: 0 })
  })
}