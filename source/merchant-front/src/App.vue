<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown, ArrowLeft, ArrowRight, Bell, Calendar, Expand, Fold, HomeFilled, Lock, Mute, Search, Setting, SwitchButton, UserFilled
} from '@element-plus/icons-vue'
import request from '@/api/request'
import authApi from '@/api/auth'
import mchApi from '@/api/mch'
import { auth, clearAuth, logout } from '@/lib/auth'
import { amount, currencyText, orderText, time } from '@/lib/format'
import { toGroups } from '@/lib/menuIcons'

const route = useRoute()
const router = useRouter()

const isPublic = computed(() => route.meta?.public === true)
const groups = computed(() => toGroups(auth.menus))
const title = computed(() => route.meta?.title || '财付宝')
const displayName = computed(() => auth.user?.realName || auth.user?.username || '未登录')
const displayDept = computed(() => auth.user?.dept || '商户中心')
// 商户中心只服务商户主体，不存在平台岗位，落点与名称都固定
const isMerchant = computed(() => true)
const homePath = computed(() => '/mch/dashboard')
const consoleName = computed(() => '商户中心')


/* ---------- 侧栏折叠：顶栏与侧栏底部共用同一状态，记忆到本地 ---------- */
const collapsed = ref(localStorage.getItem('chaipay.sidebar.collapsed') === '1')

function toggleCollapse() {
  collapsed.value = !collapsed.value
  localStorage.setItem('chaipay.sidebar.collapsed', collapsed.value ? '1' : '0')
}

/* ---------- 分组折叠：默认只展开当前路由所在分组 ---------- */
const collapsedGroups = ref(new Set())

const flatItems = computed(() => groups.value.flatMap(g => g.items))

/** 当前高亮项取「最长匹配」：/merchants 与 /merchants/applies 同组时，只让更具体的那个亮 */
const activePath = computed(() => {
  let matched = ''
  for (const item of flatItems.value) {
    const href = item.path
    if (!href) continue
    if (route.path === href || route.path.startsWith(href + '/')) {
      if (href.length > matched.length) matched = href
    }
  }
  return matched
})

function isActive(path) {
  return activePath.value === path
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
    for (const group of groups.value) {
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
  if (!auth.token || isMerchant.value) return
  try {
    const rows = await request.get('/payments/anomalies', { params: { hours: 168 }, silent: true })
    anomalyCount.value = (rows || []).length
  } catch {
    anomalyCount.value = 0
  }
}

let todoTimer = null

/* ---------- 到账播报：轮询本商户新收款，像收款提示一样报「收款到账 XX」 ---------- */
const voiceOn = ref(localStorage.getItem('chaipay.mch.voice') !== '0')
const receiptToasts = ref([])
let receiptTimer = null
let toastSeq = 0

function toggleVoice() {
  voiceOn.value = !voiceOn.value
  localStorage.setItem('chaipay.mch.voice', voiceOn.value ? '1' : '0')
  if (!voiceOn.value) stopSpeech()
}

/** 已播报过的支付单号按商户记在本地，刷新页面不会把今天的收款重念一遍 */
const receiptKey = () => `chaipay.mch.receipts.${auth.user?.subjectNo || 'mch'}`

function loadAnnounced() {
  try {
    const raw = JSON.parse(localStorage.getItem(receiptKey()) || 'null')
    return Array.isArray(raw) ? new Set(raw) : null
  } catch {
    return null
  }
}

function saveAnnounced(set) {
  localStorage.setItem(receiptKey(), JSON.stringify([...set].slice(-200)))
}

function stopSpeech() {
  if ('speechSynthesis' in window) window.speechSynthesis.cancel()
}

/** 播报文案：收款到账 128.50 泰铢 */
function receiptSpeech(r) {
  return `收款到账 ${amount(r.amountMinor, r.currency)} ${currencyText(r.currency)}`
}

function announceReceipt(r) {
  const id = ++toastSeq
  receiptToasts.value.push({ id, ...r })
  setTimeout(() => {
    receiptToasts.value = receiptToasts.value.filter(t => t.id !== id)
  }, 6000)
  if (!voiceOn.value || !('speechSynthesis' in window)) return
  const utter = new SpeechSynthesisUtterance(receiptSpeech(r))
  utter.lang = 'zh-CN'
  utter.rate = 1
  window.speechSynthesis.speak(utter)
}

async function pollReceipts() {
  if (!auth.token || isPublic.value) return
  try {
    const rows = await mchApi.receipts({ days: 1, limit: 20 })
    if (!Array.isArray(rows) || !rows.length) return
    const seen = loadAnnounced()
    if (!seen) {
      // 首次打开：今天已有的收款只记为已播报，不把历史单全念一遍
      saveAnnounced(new Set(rows.map(r => r.intentNo)))
      return
    }
    const fresh = rows.filter(r => !seen.has(r.intentNo))
    if (!fresh.length) return
    fresh.forEach(r => seen.add(r.intentNo))
    saveAnnounced(seen)
    // 一次最多补报最近 3 笔，离线久了回来不会连播几十条
    fresh.slice(-3).forEach(announceReceipt)
  } catch {
    // 轮询失败静默跳过，下一轮再试
  }
}

watch(
  () => auth.token,
  (token) => {
    if (token) {
      pollReceipts()
    } else {
      stopSpeech()
      receiptToasts.value = []
    }
  }
)

/* ---------- 全局单号检索 ---------- */
const keyword = ref('')

function doSearch() {
  const value = keyword.value.trim()
  if (!value) return
  // 商户只查自己的交易：不分前缀猜类型，直接带关键字进交易页
  router.push({ path: '/mch/payments', query: { keyword: value } })
}

/* ---------- 账号菜单：改密 / 退出 ---------- */
const pwdVisible = ref(false)
const profileVisible = ref(false)
const pwdLoading = ref(false)
const pwdRef = ref()
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 8, max: 64, message: '新密码长度需在 8-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== pwdForm.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

function openChangePassword() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdVisible.value = true
}

async function submitPassword() {
  const valid = await pwdRef.value?.validate().catch(() => false)
  if (!valid) return
  pwdLoading.value = true
  try {
    await authApi.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    pwdVisible.value = false
    ElMessage.success({ message: '密码已修改，请重新登录', duration: 5000 })
    clearAuth()
    router.replace('/login')
  } finally {
    pwdLoading.value = false
  }
}

function onUserCommand(command) {
  if (command === 'profile') {
    profileVisible.value = true
    return
  }
  if (command === 'password') {
    openChangePassword()
    return
  }
  if (command === 'logout') {
    confirmLogout()
  }
}

async function confirmLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录，确认退出？', '退出登录', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await logout()
  router.replace('/login')
  ElMessage.success({ message: '已退出登录', duration: 5000 })
}

onMounted(() => {
  tick()
  clockTimer = setInterval(tick, 1000)
  loadTodo()
  todoTimer = setInterval(loadTodo, 60000)
  pollReceipts()
  receiptTimer = setInterval(pollReceipts, 5000)
})

onBeforeUnmount(() => {
  clearInterval(clockTimer)
  clearInterval(todoTimer)
  clearInterval(receiptTimer)
})
</script>

<template>
  <router-view v-if="isPublic" />
  <div v-else class="shell">
    <!-- 顶栏：与 HIS 同一套结构 —— 左 logo/收起/面包屑，中全局检索，右待办/身份/时钟/设置 -->
    <header class="his-header">
      <div class="h-left">
        <router-link :class="{ mini: collapsed }" class="brand" :title="isMerchant ? '返回账户总览' : '返回运行总览'" :to="homePath">
          <span class="mark"><img src="/brand/mark.svg" alt="财付宝" /></span>
          <span v-if="!collapsed" class="brand-name">财付宝</span>
        </router-link>

        <button :title="collapsed ? '展开菜单' : '收起菜单'" class="h-icon" @click="toggleCollapse">
          <el-icon><Expand v-if="collapsed" /><Fold v-else /></el-icon>
        </button>

        <nav class="breadcrumb">
          <el-icon class="bc-home"><HomeFilled /></el-icon>
          <router-link class="bc-link" :to="homePath">首页</router-link>
          <el-icon class="bc-sep"><ArrowRight /></el-icon>
          <span class="bc-link">{{ consoleName }}</span>
          <el-icon class="bc-sep"><ArrowRight /></el-icon>
          <span class="bc-current">{{ title }}</span>
        </nav>
      </div>

      <div class="h-search">
        <el-input
          v-model="keyword"
          clearable
          placeholder="交易单号 / 商户订单号"
          @keyup.enter="doSearch"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <div class="h-right">
        <el-badge v-if="!isMerchant" :hidden="anomalyCount === 0" :max="99" :value="anomalyCount">
          <button class="h-icon" title="异常交易待办" @click="router.push('/anomalies')">
            <el-icon><Bell /></el-icon>
          </button>
        </el-badge>

        <button
          :class="['h-icon', { off: !voiceOn }]"
          :title="voiceOn ? '到账播报：开' : '到账播报：关'"
          @click="toggleVoice"
        >
          <el-icon><Bell v-if="voiceOn" /><Mute v-else /></el-icon>
        </button>

        <span class="h-divider"></span>

        <!-- 姓名 + 岗位：与 HIS 一致，纯文本展示，不做成按钮 -->
        <div class="h-identity">
          <el-icon><UserFilled /></el-icon>
          <span class="h-name">{{ displayName }}</span>
          <span class="h-post">{{ displayDept }}</span>
        </div>

        <span class="h-divider"></span>

        <div class="h-clock">
          <el-icon><Calendar /></el-icon>
          <span class="h-date">{{ dateText }}</span>
          <span class="h-week">{{ weekday }}</span>
          <span class="mono">{{ clock }}</span>
        </div>

        <span class="h-divider"></span>

        <!-- 设置：一个齿轮按钮，点开才是用户信息 / 修改密码 / 退出登录 -->
        <el-dropdown trigger="click" @command="onUserCommand">
          <button class="h-setting" title="设置">
            <el-icon><Setting /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item :icon="UserFilled" command="profile">用户信息</el-dropdown-item>
              <el-dropdown-item :icon="Lock" command="password">修改密码</el-dropdown-item>
              <el-dropdown-item :icon="SwitchButton" command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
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
        <router-view v-if="groups.length" />
        <div v-else style="padding: 96px 24px; text-align: center; color: #606266">
          <div style="font-size: 16px; font-weight: 600; margin-bottom: 10px">当前账号还没有可用菜单</div>
          <div style="font-size: 13px; line-height: 1.9; color: #909399">
            这个账号属于代理端岗位，对应的控制台尚未开通。<br />
            请改用运营中心或商户账号登录，或在「系统管理 · 角色权限」里给该角色分配菜单。
          </div>
        </div>
      </main>
    </div>
  </div>

  <!-- 用户信息：账号档案，点设置菜单里的「用户信息」才打开 -->
  <el-dialog v-model="profileVisible" title="用户信息" width="720px" append-to-body destroy-on-close>
    <div class="profile">
      <div class="pf-head">
        <div class="pf-avatar">{{ (displayName || '?').slice(0, 1) }}</div>
        <div class="pf-id">
          <div class="pf-name">
            {{ displayName }}
            <span v-for="role in (auth.user?.roleNames || [])" :key="role" class="pf-chip">{{ role }}</span>
          </div>
          <div class="pf-sub">
            账号 {{ auth.user?.username || '-' }} · {{ auth.user?.dept || '运营中心' }}
          </div>
        </div>
      </div>

      <div class="pf-grid">
        <div class="pf-cell"><span>登录账号</span><b>{{ auth.user?.username || '-' }}</b></div>
        <div class="pf-cell"><span>真实姓名</span><b>{{ auth.user?.realName || '-' }}</b></div>
        <div class="pf-cell"><span>所属部门</span><b>{{ auth.user?.dept || '-' }}</b></div>
        <div class="pf-cell"><span>手机号</span><b>{{ auth.user?.mobile || '-' }}</b></div>
        <div class="pf-cell"><span>账号状态</span><b>{{ auth.user?.status === 'ACTIVE' ? '正常' : (auth.user?.status || '-') }}</b></div>
        <div class="pf-cell"><span>账号创建</span><b>{{ time(auth.user?.createdAt) }}</b></div>
        <div class="pf-cell"><span>最后登录</span><b>{{ time(auth.user?.lastLoginAt) }}</b></div>
        <div class="pf-cell"><span>登录 IP</span><b class="mono">{{ auth.user?.lastLoginIp || '-' }}</b></div>
        <div class="pf-cell"><span>登录次数</span><b>{{ auth.user?.loginCount ?? 0 }} 次</b></div>
        <div class="pf-cell"><span>当前角色</span><b>{{ (auth.user?.roleCodes || []).join(' / ') || '-' }}</b></div>
      </div>
    </div>
    <template #footer>
      <el-button type="primary" @click="profileVisible = false">关闭</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="pwdVisible" title="修改密码" width="420px" append-to-body>
    <el-form ref="pwdRef" :model="pwdForm" :rules="pwdRules" label-position="top">
      <el-form-item label="原密码" prop="oldPassword">
        <el-input v-model="pwdForm.oldPassword" autocomplete="current-password" show-password type="password" />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="pwdForm.newPassword" autocomplete="new-password" placeholder="至少 8 位" show-password type="password" />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <el-input v-model="pwdForm.confirmPassword" autocomplete="new-password" show-password type="password" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="pwdVisible = false">取消</el-button>
      <el-button :loading="pwdLoading" type="primary" @click="submitPassword">确认修改</el-button>
    </template>
  </el-dialog>

  <!-- 到账播报：右上角浮层，配合语音提示 -->
  <div v-if="receiptToasts.length" class="receipt-stack">
    <div v-for="t in receiptToasts" :key="t.id" class="receipt-toast">
      <div class="rt-head">收款到账</div>
      <div class="rt-amount">{{ amount(t.amountMinor, t.currency) }}<i>{{ currencyText(t.currency) }}</i></div>
      <div class="rt-no">{{ orderText(t.orderNo) }}</div>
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

.h-icon.off {
  color: rgba(255, 255, 255, 0.45);
}

/* ---------- 到账播报浮层 ---------- */
.receipt-stack {
  position: fixed;
  top: calc(var(--his-header-h) + 12px);
  right: 16px;
  z-index: 3000;
  display: flex;
  flex-direction: column;
  gap: 8px;
  pointer-events: none;
}

.receipt-toast {
  width: 260px;
  padding: 12px 14px;
  background: #fff;
  border: 1px solid var(--his-card-border);
  border-left: 3px solid var(--his-ok);
  border-radius: 6px;
  box-shadow: 0 6px 18px rgba(11, 79, 138, 0.16);
  animation: receipt-in 0.18s ease-out;
}

.rt-head {
  font-size: 12px;
  color: var(--his-muted);
}

.rt-amount {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 600;
  color: var(--his-ok);
  font-variant-numeric: tabular-nums;
}

.rt-amount i {
  margin-left: 4px;
  font-style: normal;
  font-size: 12px;
  font-weight: 400;
  color: var(--his-muted);
}

.rt-no {
  margin-top: 4px;
  font-size: 12px;
  color: var(--his-muted);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

@keyframes receipt-in {
  from { opacity: 0; transform: translateY(-6px); }
  to { opacity: 1; transform: translateY(0); }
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

/* 齿轮设置按钮：顶栏最右侧唯一的操作入口 */
.h-setting {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #fff;
  cursor: pointer;
  transition: background-color 0.18s ease;
}

.h-setting:hover {
  background: rgba(255, 255, 255, 0.2);
}

.h-setting .el-icon {
  font-size: 18px;
}

.h-caret {
  font-size: 12px;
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

/* ---------- 用户信息弹窗 ---------- */
.profile {
  font-size: 13px;
}

.pf-head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 4px 4px 16px;
  border-bottom: 1px solid var(--his-line);
}

.pf-avatar {
  width: 52px;
  height: 52px;
  flex: 0 0 52px;
  border-radius: 50%;
  background: linear-gradient(135deg, #0b4f8a, #2a8fd0);
  color: #fff;
  font-size: 22px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pf-name {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 17px;
  font-weight: 600;
  color: var(--his-text);
}

.pf-chip {
  padding: 1px 8px;
  border-radius: 10px;
  background: #eef5fd;
  border: 1px solid #cfe3f5;
  color: #0b4f8a;
  font-size: 11.5px;
  font-weight: 500;
}

.pf-sub {
  margin-top: 5px;
  color: var(--his-muted);
  font-size: 12.5px;
}

.pf-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 1px;
  margin-top: 14px;
  border: 1px solid var(--his-line);
  border-radius: 6px;
  overflow: hidden;
  background: var(--his-line);
}

.pf-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 12px;
  background: #fff;
}

.pf-cell span {
  color: var(--his-muted);
  flex-shrink: 0;
}

.pf-cell b {
  font-weight: 500;
  color: var(--his-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
