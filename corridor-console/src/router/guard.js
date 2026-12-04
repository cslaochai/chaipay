/**
 * 路由守卫。控制台是内部运营台，没有登录态，所以这里只做两件事：
 * 标题跟随路由、切页回顶。真要接统一门户时，登录校验加在这个 beforeEach 里就行。
 */
export default function guard(router) {
  router.beforeEach((to, from, next) => {
    const title = to.meta?.title
    document.title = title ? `${title} · chaipay` : 'chaipay · 汇道'
    next()
  })

  router.afterEach(() => {
    document.querySelector('.main')?.scrollTo({ top: 0 })
  })
}
