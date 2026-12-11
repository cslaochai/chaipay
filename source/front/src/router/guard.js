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

    if (to.meta?.perm && !hasPerm(to.meta.perm)) {
      const fallback = landingPath()
      // 跨控制台的误跳不弹提示：商户进运营台路由（或反过来）直接送回自己的首页，
      // 否则每次登录都会先闪一条「没有权限」。
      const crossConsole =
        (auth.user?.subjectType === 'MERCHANT' && !String(to.path).startsWith('/mch')) ||
        (auth.user?.subjectType === 'PLATFORM' && String(to.path).startsWith('/mch'))
      if (crossConsole && fallback && fallback !== to.path) return fallback

      ElMessage.warning({ message: '当前账号没有该模块的访问权限', duration: 5000 })
      // 兜底：没有菜单可落时不再互相跳，直接渲染让后端 403 说话，避免死循环
      return fallback === to.path ? true : fallback
    }
    return true
  })

  router.afterEach(() => {
    document.querySelector('.main')?.scrollTo({ top: 0 })
  })
}
