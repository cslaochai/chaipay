<script setup>
import { computed, markRaw, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Aim, ArrowDown, ArrowLeft, ArrowRight, Bell, Calendar, ChatDotSquare, Coin, Connection,
  DocumentChecked, Expand, Fold, HomeFilled, MapLocation, Message, Money, Notebook, Odometer,
  RefreshLeft, Search, Shop, Tickets, User, Wallet, WarningFilled
} from '@element-plus/icons-vue'
import request from '@/api/request'

const route = useRoute()
const router = useRouter()

/* 分组口径与 HIS 一致：分组可折叠，条目带图标，激活项左侧白条 */
const groups = [
  {
    title: '总览',
    icon: markRaw(Odometer),
    items: [
      { path: '/dashboard', label: '运行总览', icon: markRaw(Odometer) },
      { path: '/flow/global', label: '全球跨境结算流向', icon: markRaw(Connection) },
      { path: '/flow/domestic', label: '国内支付流转', icon: markRaw(MapLocation) }
    ]
  },
  {
    title: '交易',
    icon: markRaw(Tickets),
    items: [
      { path: '/payments', label: '交易', icon: markRaw(Tickets) },
      { path: '/refunds', label: '退款管理', icon: markRaw(RefreshLeft) },
      { path: '/anomalies', label: '异常交易', icon: markRaw(WarningFilled) },
      { path: '/chaipay', label: '财付宝支付', icon: markRaw(Wallet) }
    ]
  },
  {
    title: '商户',
    icon: markRaw(Shop),
    items: [{ path: '/merchants', label: '商户管理', icon: markRaw(Shop) }]
  },
  {
    title: '资金',
    icon: markRaw(Money),
    items: [
      { path: '/settlement', label: '清算与结算', icon: markRaw(Money) },
      { path: '/accounts', label: '支付账户', icon: markRaw(Wallet) },
      { path: '/fx', label: '汇率与锁汇', icon: markRaw(Coin) }
    ]
  },
  {
    title: '核对',
    icon: markRaw(DocumentChecked),
    items: [
      { path: '/recon', label: '对账', icon: markRaw(DocumentChecked) },
      { path: '/ledger', label: '账本', icon: markRaw(Notebook) }
    ]
  },
  {
    title: '风险与争议',
    icon: markRaw(Aim),
    items: [
      { path: '/risk', label: '风控事件', icon: markRaw(Aim) },
      { path: '/disputes', label: '拒付与争议', icon: markRaw(ChatDotSquare) }
    ]
  },
  {
    title: '接入与配置',
    icon: markRaw(Message),
    items: [
      { path: '/notify', label: '通知与日志', icon: markRaw(Message) },
      { path: '/channels', label: '通道与路由', icon: markRaw(Connection) }
    ]
  }
]

const title = computed(() => route.meta?.title || '财付宝')

/* ---------- 侧栏折叠：顶栏与侧栏底部共用同一状态，记忆到本地 ---------- */
const collapsed = ref(localStorage.getItem('chaipay.sidebar.collapsed') === '1')

function toggleCollapse() {
  collapsed.value = !collapsed.value
  localStorage.setItem('chaipay.sidebar.collapsed', collapsed.value ? '1' : '0')
}

/* ---------- 分组折叠：默认只展开当前路由所在分组 ---------- */
const collapsedGroups = ref(new Set())

const flatItems = computed(() => groups.flatMap(g => g.items))

function isPathMatch(path, href) {
  return path === href || path.startsWith(href + '/')
}

function isActive(path) {
  return isPathMatch(route.path, path)
}

function groupActive(group) {
  return group.items.some(i => isActive(i.path))
}

function toggleGroup(name) {
  const next = new Set(collapsedGroups.value)
  if (next.has(name)) next.delete(name)
  else next.add(name)
  collapsedGroups.value = next
}

watch(
  () => route.path,
  () => {
    const next = new Set()
    for (const group of groups) {
      if (!groupActive(group)) next.add(group.title)
    }
    collapsedGroups.value = next
  },
  { immediate: true }
)

/* ---------- 顶栏时钟 ---------- */
const clock = ref('')
const dateText = ref('')
const weekday = ref('')
let clockTimer = null

function pad(n) {
  return String(n).padStart(2, '0')
}

function tick() {
  const d = new Date()
  dateText.value = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
  clock.value = `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
  weekday.value = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
}

/* ---------- 待办铃铛：异常池数量（静默请求，后端没起来也不弹框） ---------- */
const anomalyCount = ref(0)

async function loadTodo() {
  try {
    const rows = await request.get('/payments/anomalies', { params: { hours: 168 }, silent: true })
    anomalyCount.value = (rows || []).length
  } catch {
    anomalyCount.value = 0
  }
}

let todoTimer = null

/* ---------- 全局单号检索 ---------- */
const keyword = ref('')

function doSearch() {
  const value = keyword.value.trim()
  if (!value) return
  const upper = value.toUpperCase()
  if (upper.startsWith('PAY') || upper.startsWith('CHP')) {
    router.push({ path: '/payments', query: { intentNo: value } })
  } else if (upper.startsWith('MER')) {
    router.push({ path: '/merchants', query: { merchantNo: value } })
  } else if (upper.startsWith('STL')) {
    router.push({ path: '/settlement', query: { batchNo: value } })
  } else if (upper.startsWith('PYO')) {
    router.push({ path: '/settlement', query: { tab: 'payouts' } })
  } else if (upper.startsWith('RFN')) {
    router.push({ path: '/refunds', query: { refundNo: value } })
  } else {
    ElMessage.warning('支持的检索前缀：PAY/CHP 交易、MER 商户、STL 批次、PYO 打款、RFN 退款')
  }
}

onMounted(() => {
  tick()
  clockTimer = setInterval(tick, 1000)
  loadTodo()
  todoTimer = setInterval(loadTodo, 60000)
})

onBeforeUnmount(() => {
  clearInterval(clockTimer)
  clearInterval(todoTimer)
})
</script>

<template>
  <div class="shell">
    <!-- 顶栏：与 HIS 同一套结构 —— 左 logo/收起/面包屑，中全局检索，右待办/身份/时钟/设置 -->
    <header class="his-header">
      <div class="h-left">
        <router-link :class="{ mini: collapsed }" class="brand" title="返回运行总览" to="/dashboard">
          <span class="mark"><img src="/brand/mark.svg" alt="财付宝" /></span>
          <span v-if="!collapsed" class="brand-name">财付宝</span>
        </router-link>

        <button :title="collapsed ? '展开菜单' : '收起菜单'" class="h-icon" @click="toggleCollapse">
          <el-icon><Expand v-if="collapsed" /><Fold v-else /></el-icon>
        </button>

        <nav class="breadcrumb">
          <el-icon class="bc-home"><HomeFilled /></el-icon>
          <router-link class="bc-link" to="/dashboard">首页</router-link>
          <el-icon class="bc-sep"><ArrowRight /></el-icon>
          <span class="bc-link">运营台</span>
          <el-icon class="bc-sep"><ArrowRight /></el-icon>
          <span class="bc-current">{{ title }}</span>
        </nav>
      </div>

      <div class="h-search">
        <el-input
          v-model="keyword"
          clearable
          title="可输交易单号（PAY/CHP）、商户号（MER）、清算批次号（STL）、打款单号（PYO）、退款单号（RFN）"
          placeholder="交易单号 / 商户号 / 批次号"
          @keyup.enter="doSearch"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <div class="h-right">
        <el-badge :hidden="anomalyCount === 0" :max="99" :value="anomalyCount">
          <button class="h-icon" title="异常交易待办" @click="router.push('/anomalies')">
            <el-icon><Bell /></el-icon>
          </button>
        </el-badge>

        <span class="h-divider"></span>

        <!-- 只做身份展示，不挂账号中心：这个项目没有登录体系 -->
        <div class="h-identity">
          <el-icon><User /></el-icon>
          <span class="h-name">运营管理员</span>
          <span class="h-post">运营中心 · 清算专员</span>
        </div>

        <span class="h-divider"></span>

        <div class="h-clock">
          <el-icon><Calendar /></el-icon>
          <span class="h-date">{{ dateText }}</span>
          <span class="h-week">{{ weekday }}</span>
          <span class="mono">{{ clock }}</span>
        </div>
      </div>
    </header>

    <div class="body">
      <aside :class="{ collapsed }" class="his-sidebar">
        <nav class="nav-scroll">
          <template v-if="!collapsed">
            <div v-for="group in groups" :key="group.title" class="nav-group">
              <div :class="{ active: groupActive(group) }" class="group-title" @click="toggleGroup(group.title)">
                <el-icon class="group-icon"><component :is="group.icon" /></el-icon>
                <span class="group-label">{{ group.title }}</span>
                <el-icon class="caret">
                  <ArrowDown v-if="!collapsedGroups.has(group.title)" />
                  <ArrowRight v-else />
                </el-icon>
              </div>
              <div v-show="!collapsedGroups.has(group.title)" class="nav-items">
                <router-link
                  v-for="item in group.items"
                  :key="item.path"
                  :class="{ active: isActive(item.path) }"
                  :to="item.path"
                  class="nav-item"
                >
                  <el-icon class="item-icon"><component :is="item.icon" /></el-icon>
                  <span class="item-label">{{ item.label }}</span>
                </router-link>
              </div>
            </div>
          </template>

          <template v-else>
            <router-link
              v-for="item in flatItems"
              :key="item.path"
              :class="{ active: isActive(item.path) }"
              :title="item.label"
              :to="item.path"
              class="nav-item mini"
            >
              <el-icon><component :is="item.icon" /></el-icon>
            </router-link>
          </template>
        </nav>

        <div class="nav-foot">
          <button class="foot-btn" @click="toggleCollapse">
            <el-icon><ArrowRight v-if="collapsed" /><ArrowLeft v-else /></el-icon>
          </button>
        </div>
      </aside>

      <main class="main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell {
  height: 100%;
  display: flex;
  flex-direction: column;
}

/* ---------- 顶栏 ---------- */
.his-header {
  height: var(--his-header-h);
  flex: 0 0 var(--his-header-h);
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 0 20px;
  background: var(--his-header-bg);
  box-shadow: 0 2px 8px rgba(11, 79, 138, 0.18);
  color: #fff;
  position: relative;
  z-index: 30;
}

.h-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 232px;
  padding-right: 16px;
  border-right: 1px solid rgba(255, 255, 255, 0.3);
  text-decoration: none;
  transition: width 0.3s ease;
}

.brand.mini {
  width: 40px;
  padding-right: 0;
  border-right: none;
}

.mark {
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
}

.mark img {
  width: 24px;
  height: 24px;
  display: block;
}

.brand-name {
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.5px;
  white-space: nowrap;
}

.h-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 6px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: rgba(255, 255, 255, 0.7);
  cursor: pointer;
  transition: background-color 0.18s ease, color 0.18s ease;
}

.h-icon:hover {
  background: rgba(255, 255, 255, 0.1);
  color: #fff;
}

.h-icon .el-icon {
  font-size: 18px;
}

.breadcrumb {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
}

.bc-home,
.bc-sep {
  color: rgba(255, 255, 255, 0.7);
  font-size: 14px;
}

.bc-link {
  color: rgba(255, 255, 255, 0.7);
  text-decoration: none;
}

a.bc-link:hover {
  color: #fff;
}

.bc-current {
  color: #fff;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 全局单号检索：顶栏里不喧宾夺主，半透明白底、无重边框 */
.h-search {
  flex: 1;
  display: flex;
  justify-content: center;
  min-width: 240px;
  max-width: 420px;
}

.h-search :deep(.el-input__wrapper) {
  background: rgba(255, 255, 255, 0.12);
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.22) inset;
  border-radius: 18px;
  height: 34px;
}

.h-search :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.45) inset;
}

.h-search :deep(.el-input__inner) {
  color: #fff;
}

.h-search :deep(.el-input__inner::placeholder) {
  color: rgba(255, 255, 255, 0.55);
}

.h-search :deep(.el-input__prefix),
.h-search :deep(.el-input__suffix) {
  color: rgba(255, 255, 255, 0.7);
}

.h-right {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 13px;
  margin-left: auto;
}

.h-right :deep(.el-badge__content) {
  border: none;
}

.h-divider {
  width: 1px;
  height: 22px;
  background: rgba(255, 255, 255, 0.3);
}

.h-identity {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  white-space: nowrap;
}

.h-identity .el-icon {
  color: rgba(255, 255, 255, 0.7);
}

.h-name {
  color: #fff;
  font-weight: 500;
}

.h-post {
  color: rgba(255, 255, 255, 0.72);
}

.h-clock {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  color: #fff;
  font-weight: 500;
  white-space: nowrap;
}

.h-clock .el-icon {
  color: rgba(255, 255, 255, 0.7);
}

/* 日期用等宽数字，秒变动时前面的字符不会左右跳 */
.h-date {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-variant-numeric: tabular-nums;
}

.h-week {
  color: rgba(255, 255, 255, 0.72);
}

.h-clock .mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

/* ---------- 侧栏 ---------- */
.body {
  flex: 1;
  min-height: 0;
  display: flex;
}

.his-sidebar {
  width: var(--his-sidebar-w);
  flex: 0 0 var(--his-sidebar-w);
  display: flex;
  flex-direction: column;
  background: var(--his-sidebar-bg);
  color: #fff;
  transition: width 0.3s ease, flex-basis 0.3s ease;
}

.his-sidebar.collapsed {
  width: 64px;
  flex-basis: 64px;
}

.nav-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 10px 8px;
}

.nav-group + .nav-group {
  margin-top: 6px;
}

.group-title {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  color: rgba(255, 255, 255, 0.95);
  cursor: pointer;
  transition: background-color 0.18s ease;
}

.group-title:hover {
  background: rgba(255, 255, 255, 0.1);
}

.group-title.active {
  color: #fff;
}

.group-icon {
  font-size: 16px;
  color: rgba(255, 255, 255, 0.75);
}

.group-label {
  flex: 1;
  white-space: nowrap;
}

.caret {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.7);
}

.nav-items {
  padding-top: 2px;
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 10px 7px 32px;
  margin-top: 2px;
  border-radius: 8px;
  font-size: 13px;
  color: #c3d6e8;
  text-decoration: none;
  transition: background-color 0.18s ease, color 0.18s ease;
}

.nav-item:hover {
  background: rgba(255, 255, 255, 0.1);
  color: #fff;
}

.nav-item.active {
  background: rgba(255, 255, 255, 0.16);
  color: #fff;
}

/* 激活项左侧白条：HIS 的选中态只靠「白条 + 半透明白底」两级表达 */
.nav-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 3px;
  height: 60%;
  border-radius: 0 3px 3px 0;
  background: #fff;
}

.item-icon {
  font-size: 17px;
  color: rgba(255, 255, 255, 0.75);
}

.item-label {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.nav-item.mini {
  justify-content: center;
  padding: 10px 0;
}

.nav-item.mini .el-icon {
  font-size: 18px;
}

.nav-foot {
  flex: 0 0 auto;
  padding: 8px;
  border-top: 1px solid rgba(255, 255, 255, 0.2);
}

.foot-btn {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 8px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #c3d6e8;
  cursor: pointer;
  transition: background-color 0.18s ease, color 0.18s ease;
}

.foot-btn:hover {
  background: rgba(255, 255, 255, 0.1);
  color: #fff;
}

/* ---------- 主内容 ---------- */
.main {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  padding: 12px;
}
</style>
