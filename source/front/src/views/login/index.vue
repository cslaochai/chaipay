<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import authApi from '@/api/auth'
import { auth, landingPath } from '@/lib/auth'

const router = useRouter()
const route = useRoute()

const formRef = ref()
const loading = ref(false)
const captchaImage = ref('')
const captchaId = ref('')
const remember = ref(localStorage.getItem('chaipay.login.remember') !== '0')
const credVisible = ref(false)
const quickUser = ref('')

const form = reactive({
  username: localStorage.getItem('chaipay.login.username') || '',
  password: '',
  captchaCode: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  captchaCode: [{ required: true, message: '请输入验证码', trigger: 'blur' }]
}

/* ---------- 背景：点阵世界地图 + 以上海为枢纽的跨境链路 ----------
   坐标口径与 lib/geo.js 一致（等距圆柱投影，lon -180..180 → 0..1000，lat 84..-58 → 0..420），
   底图 world-dots.svg 由 public/geo/world.json 逐点投影生成，两边同一套公式才能对齐。 */
const MAP_W = 1000
const MAP_H = 420
const LAT_TOP = 84
const LAT_BOTTOM = -58

const CITIES = [
  { name: '上海', lon: 121.47, lat: 31.23 },
  { name: '新加坡', lon: 103.82, lat: 1.35 },
  { name: '伦敦', lon: -0.12, lat: 51.5 },
  { name: '纽约', lon: -74.0, lat: 40.71 },
  { name: '迪拜', lon: 55.27, lat: 25.2 },
  { name: '圣保罗', lon: -46.63, lat: -23.55 },
  { name: '悉尼', lon: 151.21, lat: -33.87 }
]

function project(lon, lat) {
  return [((lon + 180) / 360) * MAP_W, ((LAT_TOP - lat) / (LAT_TOP - LAT_BOTTOM)) * MAP_H]
}

/* 上海是跨境清算落点（CIPS），其余城市各引一条弧线过来 */
const arcs = (() => {
  const [x1, y1] = project(CITIES[0].lon, CITIES[0].lat)
  return CITIES.slice(1).map((city) => {
    const [x2, y2] = project(city.lon, city.lat)
    const cx = (x1 + x2) / 2
    const cy = Math.min(y1, y2) - Math.hypot(x2 - x1, y2 - y1) * 0.26
    return { name: city.name, d: `M${x1.toFixed(1)} ${y1.toFixed(1)}Q${cx.toFixed(1)} ${cy.toFixed(1)} ${x2.toFixed(1)} ${y2.toFixed(1)}` }
  })
})()

const nodes = CITIES.map((city) => {
  const [x, y] = project(city.lon, city.lat)
  return { name: city.name, x, y }
})

/* 一键登录弹窗里的凭据清单：与后端 AuthSeedData 的平台账号一一对应，顺序按角色编码排，
   便于 spanMethod 合并角色列；登录名即姓名全拼，初始口令统一 admin123。
   一键登录走正常登录链路（验证码照样由后端校验），因此每个账号都能直接进。 */
const demoAccounts = [
  { label: '平台管理员', realName: '平台管理员', username: 'admin', password: 'admin123' },
  { label: '运营专员', realName: '李承宇', username: 'lichengyu', password: 'admin123' },
  { label: '运营专员', realName: '苏航', username: 'suhang', password: 'admin123' },
  { label: '运营专员', realName: '何嘉树', username: 'hejiashu', password: 'admin123' },
  { label: '运营专员', realName: '唐棠', username: 'tangtang', password: 'admin123' },
  { label: '运营专员', realName: '高子谦', username: 'gaozhiqian', password: 'admin123' },
  { label: '财务专员', realName: '王建军', username: 'wangjianjun', password: 'admin123' },
  { label: '财务专员', realName: '赵岑', username: 'zhaocen', password: 'admin123' },
  { label: '财务专员', realName: '沈佳宁', username: 'shenjianing', password: 'admin123' },
  { label: '财务专员', realName: '周立恒', username: 'zhuliheng', password: 'admin123' },
  { label: '风控专员', realName: '韩振宇', username: 'hanzhenyu', password: 'admin123' },
  { label: '风控专员', realName: '秦朗', username: 'qinlang', password: 'admin123' },
  { label: '风控专员', realName: '顾晓峰', username: 'guxiaofeng', password: 'admin123' },
  { label: '商户运营', realName: '林思远', username: 'linsiyuan', password: 'admin123' },
  { label: '商户运营', realName: '苏芮', username: 'surui', password: 'admin123' },
  { label: '商户运营', realName: '郝明轩', username: 'haomingxuan', password: 'admin123' },
  { label: '商户运营', realName: '程景明', username: 'chengjingming', password: 'admin123' },
  { label: '资金复核', realName: '高文博', username: 'gaowenbo', password: 'admin123' },
  { label: '资金复核', realName: '蒋川', username: 'jiangchuan', password: 'admin123' },
  { label: '资金复核', realName: '卢静宜', username: 'lujingyi', password: 'admin123' },
  { label: '风控审批', realName: '卫承泽', username: 'weichengze', password: 'admin123' },
  { label: '风控审批', realName: '苗青', username: 'miaoqing', password: 'admin123' },
  { label: '客服专员', realName: '许清和', username: 'xuqinghe', password: 'admin123' },
  { label: '客服专员', realName: '范婧', username: 'fanjing', password: 'admin123' },
  { label: '客服专员', realName: '左晓宁', username: 'zuoxiaoning', password: 'admin123' },
  { label: '审计只读', realName: '纪晓东', username: 'jixiaodong', password: 'admin123' },
  { label: '审计只读', realName: '邵斌', username: 'shaobin', password: 'admin123' },
  { label: '系统运维', realName: '祁泽宇', username: 'qizeyu', password: 'admin123' },
  { label: '系统运维', realName: '黄启帆', username: 'huangqifan', password: 'admin123' }
]

/* 同一角色的若干账号：角色列按组合并，避免十几行重复同样的字 */
const roleSpans = computed(() => {
  const starts = new Map()
  let i = 0
  while (i < demoAccounts.length) {
    let j = i
    while (j + 1 < demoAccounts.length && demoAccounts[j + 1].label === demoAccounts[i].label) j++
    starts.set(i, j - i + 1)
    i = j + 1
  }
  return starts
})

const MERGED_COLUMNS = [1]

function spanMethod({ rowIndex, columnIndex }) {
  if (!MERGED_COLUMNS.includes(columnIndex)) return
  const span = roleSpans.value.get(rowIndex)
  return span ? { rowspan: span, colspan: 1 } : { rowspan: 0, colspan: 0 }
}

/**
 * 拉一张验证码。reveal=true 时后端连明文一起给（仅演示环境），顺手填进输入框，
 * 免得为了看一眼图再手敲一遍；生产关掉开关后这里自动退回“只出图”。
 */
async function loadCaptcha(reveal = true) {
  try {
    const data = await authApi.captcha(reveal)
    captchaId.value = data.captchaId
    captchaImage.value = data.image
    form.captchaCode = data.code || ''
    return data
  } catch {
    captchaImage.value = ''
    form.captchaCode = ''
    return null
  }
}

async function applyLogin(username, password, demo) {
  const data = await authApi.login({
    username,
    password,
    captchaId: demo ? '' : captchaId.value,
    captchaCode: demo ? '' : form.captchaCode.trim(),
    demo
  })
  // 商户是独立产品（商户中心 5177），运营台不接受商户账号
  if (data.user?.subjectType === 'MERCHANT') {
    throw new Error('MERCHANT_ON_OPS')
  }
  auth.token = data.token
  auth.user = data.user
  auth.roles = data.roles || []
  auth.permissions = data.permissions || []
  localStorage.setItem('chaipay.token', data.token)
  localStorage.setItem('chaipay.user', JSON.stringify(data.user))
  auth.menus = await authApi.menus()
  auth.loaded = true
}

async function submit() {
  if (loading.value) return
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await applyLogin(form.username.trim(), form.password, false)
    localStorage.setItem('chaipay.login.remember', remember.value ? '1' : '0')
    if (remember.value) localStorage.setItem('chaipay.login.username', form.username.trim())
    else localStorage.removeItem('chaipay.login.username')
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : landingPath()
    router.replace(redirect)
  } catch (err) {
    // 失败原因由请求层统一提示；验证码是一次性的，失败后必须换一张
    if (err?.message === 'MERCHANT_ON_OPS') {
      ElMessage.error({ message: '商户账号请从商户中心登录：http://localhost:5177', duration: 6000 })
    }
    loadCaptcha()
  } finally {
    loading.value = false
  }
}

/* 一键登录：填好账号密码 → 换一张带明文的验证码填进去 → 走正常登录链路（验证码照样后端校验） */
async function quickLogin(item) {
  if (loading.value) return
  loading.value = true
  quickUser.value = item.username
  try {
    form.username = item.username
    form.password = item.password
    credVisible.value = false
    const captcha = await loadCaptcha(true)

    if (!captcha || !captcha.code) {
      // 明文开关关掉了：只填账号密码和验证码图，剩最后一位交给用户
      ElMessage.info({ message: '验证码已更新，请手动补上验证码后登录', duration: 5000 })
      return
    }

    await applyLogin(item.username, item.password, false)
    ElMessage.success('登录成功')
    router.replace(landingPath())
  } catch (err) {
    // 失败原因由请求层统一提示（口令被改过、账号停用等），这里只把一次性验证码换新
    if (err?.message === 'MERCHANT_ON_OPS') {
      ElMessage.error({ message: '商户账号请从商户中心登录：http://localhost:5177', duration: 6000 })
    }
    loadCaptcha()
  } finally {
    loading.value = false
    quickUser.value = ''
  }
}

onMounted(() => {
  // 上次没勾「记住用户名」就不把账号带回来，避免换了人用同一台机器还留着前一个账号
  if (!remember.value) form.username = ''
  loadCaptcha(true)
})
</script>

<template>
  <div class="login-page">
    <!-- 背景：点阵世界地图 + 跨境链路弧线，只做氛围，不承载信息 -->
    <div aria-hidden="true" class="backdrop">
      <div class="grid"></div>
      <div class="globe">
        <div class="globe-map"></div>
        <svg class="globe-arcs" preserveAspectRatio="none" viewBox="0 0 1000 420">
          <defs>
            <linearGradient id="arcGradient" x1="0" x2="1" y1="0" y2="0">
              <stop offset="0%" stop-color="#7FD3FF" stop-opacity="0" />
              <stop offset="45%" stop-color="#9BE3FF" stop-opacity="0.85" />
              <stop offset="100%" stop-color="#4FE0C8" stop-opacity="0.1" />
            </linearGradient>
          </defs>
          <g class="arcs">
            <path v-for="arc in arcs" :key="arc.d" :d="arc.d" />
          </g>
          <g class="nodes">
            <circle v-for="node in nodes" :key="node.name" :cx="node.x" :cy="node.y" r="5.4" class="halo" />
            <circle v-for="node in nodes" :key="node.name + '-dot'" :cx="node.x" :cy="node.y" r="1.9" class="dot" />
          </g>
        </svg>
      </div>
      <div class="vignette"></div>
    </div>

    <header class="topbar">
      <div class="tb-brand">
        <span class="tb-mark"><img alt="财付宝" src="/brand/mark.svg" /></span>
        <span class="tb-name">财付宝</span>
        <span class="tb-sep"></span>
        <span class="tb-en">CHAIPAY</span>
      </div>
      <span class="tb-tag">运营台 · Console</span>
    </header>

    <main class="stage">
      <section class="brand">
        <p class="eyebrow"><i></i>CROSS-BORDER SETTLEMENT PLATFORM</p>
        <h1>财付宝</h1>
        <p class="brand-en">CHAIPAY</p>
      </section>

      <section class="card">
        <div class="card-head">
          <h2>账号登录</h2>
          <p>SIGN IN</p>
        </div>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          hide-required-asterisk
          label-position="top"
          size="large"
          @keyup.enter="submit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" :prefix-icon="User" autocomplete="username" placeholder="请输入用户名" />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              :prefix-icon="Lock"
              autocomplete="current-password"
              placeholder="请输入密码"
              show-password
              type="password"
            />
          </el-form-item>

          <el-form-item label="验证码" prop="captchaCode">
            <div class="captcha-row">
              <el-input v-model="form.captchaCode" maxlength="4" placeholder="请输入验证码" />
              <button class="captcha" title="点击刷新验证码" type="button" @click="loadCaptcha()">
                <img v-if="captchaImage" alt="验证码" :src="captchaImage" />
                <span v-else>点击刷新</span>
              </button>
            </div>
          </el-form-item>

          <div class="form-row">
            <el-checkbox v-model="remember">记住用户名</el-checkbox>
          </div>

          <el-button class="login-btn" :loading="loading" type="primary" @click="submit">登 录</el-button>
          <el-button class="cred-btn" plain type="primary" @click="credVisible = true">登录凭据</el-button>
        </el-form>
      </section>
    </main>

    <footer class="foot">
      <span>© 2026 ChaiPay · 仅限授权人员使用</span>
      <span>v1.0.0</span>
    </footer>

    <el-dialog v-model="credVisible" title="登录凭据" top="8vh" width="min(720px, 92vw)">
      <p class="cred-hint">初始口令统一为 <b>admin123</b>，点「一键登录」直接进入</p>
      <el-table
        border
        class="cred-table"
        max-height="60vh"
        size="small"
        :data="demoAccounts"
        :span-method="spanMethod"
      >
        <el-table-column label="姓名" prop="realName" width="104" />
        <el-table-column label="角色" prop="label" width="120" />
        <el-table-column label="登录名" min-width="140">
          <template #default="{ row }"><span class="cred-code">{{ row.username }}</span></template>
        </el-table-column>
        <el-table-column align="center" label="操作" width="112">
          <template #default="{ row }">
            <button class="quick-btn" :disabled="loading" type="button" @click="quickLogin(row)">
              {{ quickUser === row.username ? '登录中…' : '一键登录' }}
            </button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button size="small" @click="credVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* ============================================================
   登录页：深色底 + 点阵世界地图 + 右侧白卡
   底色走夜间航海蓝，与运营台浅色内页形成「登录入口 / 业务后台」的分层，
   卡内的控件仍沿用 --his-* 令牌，进入系统后视觉不断档。
   ============================================================ */
.login-page {
  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(1200px 780px at 20% -8%, rgba(26, 124, 196, 0.5), transparent 64%),
    radial-gradient(900px 620px at 88% 92%, rgba(14, 148, 136, 0.2), transparent 64%),
    linear-gradient(154deg, #06192f 0%, #072a4c 48%, #04162a 100%);
  color: #fff;
}

.backdrop {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}

/* 经纬网格：只在中段可见，压住纯渐变的塑料感 */
.grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.05) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.05) 1px, transparent 1px);
  background-size: 84px 84px;
  mask-image: radial-gradient(120% 90% at 50% 40%, #000 30%, transparent 76%);
}

.globe {
  position: absolute;
  left: 50%;
  bottom: 4vh;
  width: min(1180px, 100vw);
  aspect-ratio: 1000 / 420;
  transform: translateX(-50%);
}

.globe-map {
  position: absolute;
  inset: 0;
  background: url('/brand/world-dots.svg') center / 100% 100% no-repeat;
  opacity: 0.26;
  mask-image: radial-gradient(84% 90% at 50% 50%, #000 30%, transparent 84%);
}

.globe-arcs {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.arcs path {
  fill: none;
  stroke: url(#arcGradient);
  stroke-width: 1.2;
  stroke-dasharray: 3 8;
  animation: arc-flow 9s linear infinite;
}

@keyframes arc-flow {
  to {
    stroke-dashoffset: -110;
  }
}

.nodes .halo {
  fill: #7fd3ff;
  opacity: 0.16;
}

.nodes .dot {
  fill: #bfefff;
  opacity: 0.85;
}

.vignette {
  position: absolute;
  inset: 0;
  background: radial-gradient(70% 60% at 62% 46%, transparent 40%, rgba(3, 12, 24, 0.55) 100%);
}

/* ---------------------------------------------------------------- 顶栏 */
.topbar {
  position: relative;
  z-index: 2;
  flex: none;
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 0 40px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.07);
}

.tb-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.tb-mark {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
}

.tb-mark img {
  width: 22px;
  height: 22px;
}

.tb-name {
  font-size: 17px;
  font-weight: 600;
  letter-spacing: 3px;
}

.tb-sep {
  width: 1px;
  height: 15px;
  background: rgba(255, 255, 255, 0.22);
}

.tb-en {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.5);
  letter-spacing: 2.5px;
}

.tb-tag {
  padding: 4px 10px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 4px;
  color: rgba(255, 255, 255, 0.62);
  font-size: 12px;
  letter-spacing: 1px;
}

/* ---------------------------------------------------------------- 主体 */
.stage {
  position: relative;
  z-index: 2;
  flex: 1;
  width: min(1120px, 92vw);
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(300px, 1fr) 404px;
  align-items: center;
  gap: clamp(40px, 7vw, 104px);
  padding: 56px 0;
}

/* 品牌区压在地图之上：垫一层径向暗场，点阵退到后面，标题才立得住 */
.brand {
  position: relative;
  max-width: 460px;
}

.brand::before {
  content: '';
  position: absolute;
  inset: -70px -90px -70px -70px;
  background: radial-gradient(58% 62% at 34% 50%, rgba(3, 15, 29, 0.68), rgba(3, 15, 29, 0) 76%);
  pointer-events: none;
  z-index: -1;
}

.eyebrow {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 0 0 26px;
  color: rgba(155, 227, 255, 0.78);
  font-size: 11px;
  letter-spacing: 3.2px;
}

.eyebrow i {
  width: 30px;
  height: 1px;
  background: rgba(155, 227, 255, 0.55);
}

.brand h1 {
  margin: 0;
  font-size: clamp(34px, 3.4vw, 48px);
  font-weight: 700;
  letter-spacing: 10px;
  text-indent: 10px;
  line-height: 1.15;
  text-shadow: 0 6px 30px rgba(4, 20, 38, 0.5);
}

.brand-en {
  margin: 14px 0 0;
  color: rgba(255, 255, 255, 0.46);
  font-size: 13px;
  letter-spacing: 9px;
  text-indent: 9px;
}

/* ---------------------------------------------------------------- 登录卡 */
.card {
  position: relative;
  padding: 32px 34px 28px;
  border-radius: 10px;
  background: #fff;
  box-shadow:
    0 30px 70px rgba(2, 10, 22, 0.48),
    0 2px 0 rgba(255, 255, 255, 0.06) inset;
  color: var(--his-text);
}

.card-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 22px;
  padding-bottom: 16px;
  border-bottom: 1px solid #e9f0f7;
}

.card-head h2 {
  margin: 0;
  font-size: 19px;
  font-weight: 600;
  color: #0e3a5f;
  letter-spacing: 2px;
}

.card-head p {
  margin: 0;
  color: #a9bccd;
  font-size: 10px;
  letter-spacing: 3px;
}

.card :deep(.el-form-item) {
  margin-bottom: 16px;
}

.card :deep(.el-form-item__label) {
  padding-bottom: 6px;
  color: #4b6a80;
  font-size: 13px;
  line-height: 1.4;
}

.card :deep(.el-input__wrapper) {
  border-radius: 6px;
  min-height: 42px;
  padding: 1px 12px;
}

.captcha-row {
  display: grid;
  grid-template-columns: 1fr 104px;
  gap: 10px;
  width: 100%;
}

.captcha {
  height: 42px;
  padding: 0;
  border: 1px solid #d7e4f0;
  border-radius: 6px;
  background: #f4f9fd;
  cursor: pointer;
  overflow: hidden;
}

.captcha img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.captcha span {
  color: var(--his-muted);
  font-size: 12px;
}

.form-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 2px 0 20px;
}

.login-btn {
  width: 100%;
  height: 44px;
  font-size: 15px;
  letter-spacing: 6px;
  border-radius: 6px;
}

.cred-btn {
  width: 100%;
  height: 40px;
  margin: 12px 0 0;
  border-radius: 6px;
}

/* ---------------------------------------------------------------- 页脚 */
.foot {
  position: relative;
  z-index: 2;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 40px;
  color: rgba(255, 255, 255, 0.34);
  font-size: 12px;
  letter-spacing: 0.5px;
}

/* ---------------------------------------------------------------- 凭据弹窗 */
.cred-hint {
  margin: 0 0 10px;
  color: var(--his-muted);
  font-size: 12px;
  line-height: 1.6;
}

.cred-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  color: var(--his-text);
}

/* 弹窗里的账号行：与 HIS 登录页的「一键登录」同款轻量文字按钮 */
.quick-btn {
  padding: 1px 10px;
  border: 1px solid #bbd5ec;
  border-radius: 4px;
  background: #f2f8fd;
  color: var(--his-primary);
  font-size: 12px;
  line-height: 20px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.quick-btn:hover:not(:disabled) {
  border-color: var(--his-primary);
  background: var(--his-primary);
  color: #fff;
}

.quick-btn:disabled {
  color: var(--his-muted);
  cursor: not-allowed;
}

@media (max-width: 900px) {
  .topbar {
    padding: 0 20px;
  }

  .stage {
    grid-template-columns: 1fr;
    justify-items: center;
    gap: 28px;
    padding: 32px 0 40px;
  }

  .brand {
    text-align: center;
  }

  .eyebrow {
    justify-content: center;
  }

  .card {
    width: min(404px, 100%);
  }

  .foot {
    padding: 14px 20px;
    flex-direction: column;
    gap: 6px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .arcs path {
    animation: none;
  }
}

/* 矮屏（笔记本 768/800 高）：收掉上下留白，卡内也压一档，避免整页要滚动才看得全 */
@media (max-height: 820px) and (min-width: 901px) {
  .stage {
    padding: 28px 0;
  }

  .card {
    padding: 26px 30px 24px;
  }

  .card-head {
    margin-bottom: 18px;
    padding-bottom: 12px;
  }

  .card :deep(.el-form-item) {
    margin-bottom: 12px;
  }

  .brand h1 {
    font-size: 40px;
  }
}
</style>