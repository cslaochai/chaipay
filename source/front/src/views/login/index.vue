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

/* 一键登录弹窗里的凭据清单：与后端 AuthSeedData 的平台账号一一对应，顺序按角色编码排，
   便于 spanMethod 合并角色列；登录名即姓名全拼，初始口令统一 admin123。
   一键登录走正常登录链路（验证码照样由后端校验），因此每个账号都能直接进。 */
const demoAccounts = [
  { label: '超级管理员', realName: '管理员', username: 'admin', password: 'admin123' },
  { label: '运营专员', realName: '李想', username: 'lixiang', password: 'admin123' },
  { label: '运营专员', realName: '苏醒', username: 'suxing', password: 'admin123' },
  { label: '运营专员', realName: '何川', username: 'hechuan', password: 'admin123' },
  { label: '运营专员', realName: '唐棠', username: 'tangtang', password: 'admin123' },
  { label: '运营专员', realName: '高远', username: 'gaoyuan', password: 'admin123' },
  { label: '财务专员', realName: '王楷', username: 'wangkai', password: 'admin123' },
  { label: '财务专员', realName: '赵岑', username: 'zhaocen', password: 'admin123' },
  { label: '财务专员', realName: '沈青', username: 'shenqing', password: 'admin123' },
  { label: '财务专员', realName: '周航', username: 'zhouhang', password: 'admin123' },
  { label: '风控专员', realName: '韩铮', username: 'hanzheng', password: 'admin123' },
  { label: '风控专员', realName: '秦朗', username: 'qinlang', password: 'admin123' },
  { label: '风控专员', realName: '顾清', username: 'guqing', password: 'admin123' },
  { label: '商户运营', realName: '林墨', username: 'linmo', password: 'admin123' },
  { label: '商户运营', realName: '苏芮', username: 'surui', password: 'admin123' },
  { label: '商户运营', realName: '郝然', username: 'haoran', password: 'admin123' },
  { label: '商户运营', realName: '程曦', username: 'chengxi', password: 'admin123' },
  { label: '资金复核', realName: '高铭', username: 'gaoming', password: 'admin123' },
  { label: '资金复核', realName: '蒋川', username: 'jiangchuan', password: 'admin123' },
  { label: '资金复核', realName: '卢珊', username: 'lushan', password: 'admin123' },
  { label: '风控审批', realName: '卫宁', username: 'weining', password: 'admin123' },
  { label: '风控审批', realName: '苗青', username: 'miaoqing', password: 'admin123' },
  { label: '客服专员', realName: '许乐', username: 'xule', password: 'admin123' },
  { label: '客服专员', realName: '范婧', username: 'fanjing', password: 'admin123' },
  { label: '客服专员', realName: '左一', username: 'zuoyi', password: 'admin123' },
  { label: '审计只读', realName: '纪然', username: 'jiran', password: 'admin123' },
  { label: '审计只读', realName: '邵斌', username: 'shaobin', password: 'admin123' },
  { label: '系统运维', realName: '祁斯', username: 'qisi', password: 'admin123' },
  { label: '系统运维', realName: '黄旭', username: 'huangxu', password: 'admin123' }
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
    localStorage.setItem('chaipay.login.username', form.username.trim())
    localStorage.setItem('chaipay.login.remember', remember.value ? '1' : '0')
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : landingPath()
    router.replace(redirect)
  } catch {
    // 失败原因由请求层统一提示；验证码是一次性的，失败后必须换一张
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
  } catch {
    // 失败原因由请求层统一提示（口令被改过、账号停用等），这里只把一次性验证码换新
    loadCaptcha()
  } finally {
    loading.value = false
    quickUser.value = ''
  }
}

onMounted(() => loadCaptcha(true))
</script>

<template>
  <div class="login-page">
    <div class="login-grid"></div>

    <section class="intro">
      <div class="brand">
        <span class="brand-mark"><img alt="财付宝" src="/brand/mark.svg" /></span>
        <div>
          <h1>财付宝</h1>
          <p>跨境收单 · 资金清算 · 运营台</p>
        </div>
      </div>

      <h2>把一笔钱，从授权走到出款</h2>
      <p class="lede">
        统一受理、路由、计费、记账、清算、对账与出款。运营台的每个页面都对应一个真实工位，
        而不是一组演示卡片。
      </p>

      <ul class="points">
        <li><b>收单</b><span>卡与本地支付方式统一建模，授权/请款/退款/拒付全状态机</span></li>
        <li><b>资金</b><span>双分录账本、清算批次、出款回执，余额随时可追溯</span></li>
        <li><b>风控</b><span>规则命中留痕，异常池与拒付举证在同一个工作台闭环</span></li>
      </ul>

      <p class="foot">ChaiPay Platform · 2026</p>
    </section>

    <section class="panel">
      <div class="panel-head">
        <h3>运营台登录</h3>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" autocomplete="username" placeholder="请输入用户名">
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" autocomplete="current-password" placeholder="请输入密码" show-password type="password">
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>

        <el-form-item prop="captchaCode">
          <template #label>
            <span class="label-row">
              验证码
              <em>已自动填充，可点图刷新</em>
            </span>
          </template>
          <div class="captcha-row">
            <el-input v-model="form.captchaCode" maxlength="4" placeholder="请输入右侧 4 位验证码" />
            <button class="captcha" title="点击刷新" type="button" @click="loadCaptcha()">
              <img v-if="captchaImage" :src="captchaImage" alt="验证码" />
              <span v-else>点击刷新</span>
            </button>
          </div>
        </el-form-item>

        <div class="row">
          <el-checkbox v-model="remember">记住用户名</el-checkbox>
          <span class="hint">连续输错请联系管理员解锁</span>
        </div>

        <el-button class="submit" :loading="loading" type="primary" @click="submit">
          登 录
        </el-button>
      </el-form>

      <div class="demo">
        <el-button class="demo-btn" plain size="large" @click="credVisible = true">
          登录凭据
        </el-button>
        <p class="demo-tip">打开凭据清单，选个角色直接进运营台，账号、密码、验证码一并填好</p>
      </div>

      <el-dialog v-model="credVisible" class="cred-dialog" title="体验账号凭据" top="8vh" width="min(760px, 92vw)">
        <p class="cred-hint">
          登录名即姓名全拼，初始口令统一为 <b>admin123</b>；账号权限按角色分配，点「一键登录」直接进入运营台
        </p>
        <el-table
          class="cred-table"
          border
          max-height="60vh"
          size="small"
          :data="demoAccounts"
          :span-method="spanMethod"
        >
          <el-table-column label="姓名" width="104" prop="realName" />
          <el-table-column label="角色" width="120" prop="label" />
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
          <div class="cred-footer">
            <span class="cred-note">每个账号只拿到自己角色的菜单与按钮；商户、代理账号在用户管理里维护</span>
            <el-button size="small" @click="credVisible = false">关闭</el-button>
          </div>
        </template>
      </el-dialog>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  min-height: 100%;
  display: grid;
  grid-template-columns: minmax(360px, 1.15fr) minmax(360px, 460px);
  align-items: center;
  gap: 48px;
  padding: 6vh 7vw;
  overflow: hidden;
  background:
    radial-gradient(900px 600px at 8% 12%, rgba(32, 132, 200, 0.5), transparent 60%),
    linear-gradient(135deg, #062a4a 0%, #0b4f8a 55%, #0a3d6b 100%);
}

.login-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.05) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.05) 1px, transparent 1px);
  background-size: 56px 56px;
  mask-image: linear-gradient(180deg, rgba(0, 0, 0, 0.9), transparent 85%);
}

.intro {
  position: relative;
  color: #fff;
  max-width: 620px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 46px;
}

.brand-mark {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 44px;
}

.brand-mark img {
  width: 28px;
  height: 28px;
}

.brand h1 {
  margin: 0;
  font-size: 24px;
  letter-spacing: 2px;
}

.brand p {
  margin: 4px 0 0;
  color: rgba(255, 255, 255, 0.66);
  font-size: 12px;
  letter-spacing: 1px;
}

.intro h2 {
  margin: 0 0 16px;
  font-size: clamp(26px, 2.4vw, 36px);
  font-weight: 650;
  letter-spacing: 1px;
}

.lede {
  margin: 0 0 34px;
  max-width: 520px;
  color: rgba(255, 255, 255, 0.72);
  line-height: 1.9;
  font-size: 14px;
}

.points {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 16px;
  max-width: 560px;
}

.points li {
  display: grid;
  grid-template-columns: 52px 1fr;
  gap: 14px;
  align-items: baseline;
  padding: 14px 16px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.06);
  backdrop-filter: blur(2px);
}

.points b {
  color: #8fd3ff;
  font-weight: 600;
}

.points span {
  color: rgba(255, 255, 255, 0.75);
  line-height: 1.7;
  font-size: 13px;
}

.foot {
  margin: 46px 0 0;
  color: rgba(255, 255, 255, 0.42);
  font-size: 12px;
  letter-spacing: 1px;
}

.panel {
  position: relative;
  width: 100%;
  padding: 38px 38px 30px;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 24px 70px rgba(3, 24, 44, 0.38);
}

.panel-head h3 {
  margin: 0 0 26px;
  font-size: 22px;
  color: var(--his-text);
}

.captcha-row {
  display: grid;
  grid-template-columns: 1fr 118px;
  gap: 10px;
  width: 100%;
}

.captcha {
  height: 40px;
  padding: 0;
  border: 1px solid var(--his-line);
  border-radius: 6px;
  background: #f6fafe;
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

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: -4px 0 20px;
}

.hint {
  color: var(--his-muted);
  font-size: 12px;
}

.submit {
  width: 100%;
  height: 44px;
  font-size: 16px;
  letter-spacing: 6px;
}

.demo {
  margin-top: 26px;
  padding-top: 18px;
  border-top: 1px dashed var(--his-line);
  text-align: center;
}

.demo-btn {
  width: 100%;
  height: 40px;
  color: var(--his-primary);
  border-color: #bbd5ec;
  background: #f2f8fd;
}

.demo-btn:hover {
  color: #fff;
  border-color: var(--his-primary);
  background: var(--his-primary);
}

.demo-tip {
  margin: 10px 0 0;
  color: var(--his-muted);
  font-size: 12px;
  line-height: 1.6;
}

.label-row {
  display: inline-flex;
  align-items: baseline;
  gap: 8px;
}

.label-row em {
  color: var(--his-muted);
  font-size: 12px;
  font-style: normal;
  font-weight: 400;
}

.cred-hint {
  margin: 0 0 10px;
  color: var(--his-muted);
  font-size: 12px;
  line-height: 1.6;
}

.cred-code {
  font-family: Consolas, Menlo, monospace;
  color: var(--his-text);
}

.cred-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.cred-note {
  color: var(--his-muted);
  font-size: 12px;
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

@media (max-width: 1024px) {
  .login-page {
    grid-template-columns: 1fr;
    gap: 28px;
    padding: 5vh 5vw;
  }

  .intro {
    display: none;
  }

  .panel {
    max-width: 460px;
    margin: 0 auto;
  }
}
</style>
