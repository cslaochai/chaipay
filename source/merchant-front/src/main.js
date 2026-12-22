import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import './styles.css'

import App from './App.vue'
import router from './router/index'
import { setupPermission } from './lib/directive'
import ListPager from './components/ListPager.vue'

const app = createApp(App)
setupPermission(app)
app.use(ElementPlus, { locale: zhCn })
app.use(router)
// 列表分页全站统一，页面直接用 <ListPager>，不再各自引 el-pagination
app.component('ListPager', ListPager)

/**
 * 首屏等路由把「令牌 → 用户 / 菜单」解析完再挂载。
 * 直接 mount 的话，此刻当前路由还是初始的 START_LOCATION（没有 meta），
 * App 会按「非公开页」渲染出一套运营台顶栏和空侧栏，等守卫跑完才跳登录页——
 * 也就是刷新时先闪一下主界面再跳走。这段等待由 index.html 里的启动页盖住。
 */
router.isReady().finally(() => app.mount('#app'))
