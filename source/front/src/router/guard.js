import { ElMessage } from 'element-plus'
import { auth, clearAuth, currentToken, hasPerm, landingPath, loadProfile } from '@/lib/auth'

/**
 * 路由守卫：未登录去登录页，已登录但资料/菜单未加载时先拉一次，最后按 meta.perm 拦模块。
 * 只做前端可达性控制；真正的权限判定在后端（接口 403 + 方法级鉴权）。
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

    // 商户属于另一个产品（商户中心 5177）：运营台直接清态，指回去，避免进到没有菜单的空壳
    if (auth.user?.subjectType === 'MERCHANT') {
      clearAuth()
      ElMessage.warning({ message: '商户账号请从商户中心登录（http://localhost:5177）', duration: 6000 })
      return { path: '/login' }
    }

    if (to.meta?.perm && !hasPerm(to.meta.perm)) {
      const fallback = landingPath()
      // 说清楚「哪个模块」不属于本岗位，比一句「没有该模块的访问权限」好定位
      ElMessage.warning({ message: `当前岗位没有「${to.meta.title || '该模块'}」的访问权限`, duration: 4000 })
      // 兜底：没有菜单可落时不再互相跳，直接渲染让后端 403 说话，避免死循环
      return fallback === to.path ? true : fallback
    }
    return true
  })

  router.afterEach(() => {
    document.querySelector('.main')?.scrollTo({ top: 0 })
  })
}
