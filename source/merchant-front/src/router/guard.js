import { ElMessage } from 'element-plus'
import { auth, clearAuth, currentToken, landingPath, loadProfile } from '@/lib/auth'

/**
 * 商户中心守卫：
 * 1. 未登录回登录页；
 * 2. 平台账号误入本站直接拒绝（这是两个产品，不靠隐藏菜单区分）；
 * 3. 已登录但身份还没加载时先拉一次 /auth/info。
 *
 * 页面与菜单都写死在前端，这里不再按 meta.perm 拦模块：一个商户一个账号，
 * 进来就能用全部功能，真正的越权由后端按 MchContext 里的商户号兜底。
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

    return true
  })

  router.afterEach(() => {
    document.querySelector('.main')?.scrollTo({ top: 0 })
  })
}