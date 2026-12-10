/**
 * 路由守卫。控制台是内部运营台、没有登录态，这里只做切页回顶。
 * 浏览器标题固定取 index.html 的 <title>，不随路由改写；页面内面包屑仍用 meta.title。
 * 真要接统一门户时，登录校验加在这个 beforeEach 里就行。
 */
export default function guard(router) {
  router.beforeEach((to, from, next) => {
    next()
  })

  router.afterEach(() => {
    document.querySelector('.main')?.scrollTo({ top: 0 })
  })
}
