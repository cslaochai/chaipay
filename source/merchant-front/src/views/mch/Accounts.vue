<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import mchApi from '@/api/mch'
import { auth, hasPerm } from '@/lib/auth'
import { decimals, mccText, money, riskText, time } from '@/lib/format'

/**
 * 商户账户与结算。
 *
 * 资金按三段展示，不合成一个「总资产」：可用余额看能不能动，待结算是还欠你的，
 * 累计已打款是已经落到结算卡的。三个数来源不同，混在一起就没人能对账。
 *
 * 页签按主流商户后台拆：账户信息 / 结算卡 / 子账号 / 开发者。
 * 子账号只有商户管理员能看（mch:user:manage），其余角色这一页签直接不出现。
 */
const loading = ref(true)
const tab = ref('account')
const profile = ref(null)
const overview = ref(null)
const accounts = ref([])
const cards = ref([])
const users = ref([])
const dev = ref(null)
const showSecret = ref(false)

/* 结算设置：周期、自动打款、起结金额，改完对下一周期生效 */
const settings = ref(null)
const settingsForm = reactive({ settleCycle: 'T1', autoPayout: true, minPayout: 0 })
const savingSettings = ref(false)

/* Webhook 投递记录 */
const events = ref([])
const eventsLoading = ref(false)

/* 接入示例：网关当前是单应用模式，统一使用 application.yml 里的 chaipay.app-id。
   本页上方的 appId 标识商户主体，apiSecret 用于回调验签，二者都不参与下单验签。 */
const DEMO_APP_ID = '2021000000000001'

const orderSnippet = `Map<String, String> p = new TreeMap<>();       // 升序即待签串顺序
p.put("app_id", "${DEMO_APP_ID}");
p.put("method", "chaipay.trade.precreate");
p.put("charset", "utf-8");
p.put("version", "1.0");
p.put("timestamp", LocalDateTime.now().format(FMT));
p.put("sign_type", "RSA2");
p.put("out_trade_no", "ORD" + System.currentTimeMillis());
p.put("total_amount", "128.00");               // 按币种小数位，JPY 写 "1280"
p.put("currency", "USD");
p.put("subject", "Order demo");

// 待签串：按 key 升序，剔除 sign、sign_type 与空值，用 & 连接
String canonical = p.entrySet().stream()
        .filter(e -> !"sign_type".equals(e.getKey()))
        .map(e -> e.getKey() + "=" + e.getValue())
        .collect(Collectors.joining("&"));

Signature signer = Signature.getInstance("SHA256withRSA");
signer.initSign(KeyFactory.getInstance("RSA").generatePrivate(
        new PKCS8EncodedKeySpec(Base64.getDecoder().decode(APP_PRIVATE_KEY))));
signer.update(canonical.getBytes(StandardCharsets.UTF_8));
p.put("sign", Base64.getEncoder().encodeToString(signer.sign()));

// form 提交到 /openapi/chaipay/trade/precreate
// 返回 code=10000 即受理成功，qr_code 交买家打开，trade_no 用于查单与收银台`

const notifySnippet = `POST {你配置的回调地址}
Content-Type: application/json
X-Chaipay-Event-Id: evt_xxx          // 事件号，按它去重
X-Chaipay-Event-Type: payment.succeeded
X-Chaipay-Timestamp: 1765900000
X-Chaipay-Signature: v1=<hex>

// 验签：hex(HmacSHA256(apiSecret, eventId + "." + timestamp + "." + payload))`

const apiParams = [
  { name: 'app_id', required: '是', desc: '应用号。演示网关为单应用模式，统一填 ' + DEMO_APP_ID },
  { name: 'out_trade_no', required: '是', desc: '商户订单号，商户侧唯一。同号重复提交返回同一张码，不会产生第二笔待付交易' },
  { name: 'total_amount', required: '是', desc: '金额，主单位字符串，按币种小数位传（USD 两位、JPY 零位）' },
  { name: 'currency', required: '否', desc: '交易币种，默认 CNY' },
  { name: 'subject', required: '否', desc: '订单标题，显示在收银台' },
  { name: 'notify_url', required: '否', desc: '回调地址，不传用平台默认地址' },
  { name: 'sign', required: '是', desc: 'RSA2 签名，Base64，待签串规则见下方示例' }
]

const CYCLE_TEXT = { T1: 'T+1 次日', T3: 'T+3 三日', WEEKLY: '每周固定日' }
const EVENT_STATUS = {
  PENDING: { text: '待投递', type: 'warning' },
  SENT: { text: '已投递', type: 'success' },
  FAILED: { text: '投递失败', type: 'danger' }
}

function fillSettings(s) {
  settings.value = s
  if (!s) return
  settingsForm.settleCycle = s.settleCycle || 'T1'
  settingsForm.autoPayout = !!s.autoPayout
  settingsForm.minPayout = (s.minPayoutMinor || 0) / Math.pow(10, decimals(s.currency))
}

async function loadSettings() {
  fillSettings(await mchApi.settlementSettings())
}

async function saveSettings() {
  savingSettings.value = true
  try {
    const s = await mchApi.updateSettlementSettings({
      settleCycle: settingsForm.settleCycle,
      autoPayout: settingsForm.autoPayout,
      minPayoutMinor: Math.round((settingsForm.minPayout || 0) * Math.pow(10, decimals(currency.value)))
    })
    fillSettings(s)
    ElMessage.success('结算设置已保存，对下一结算周期生效')
  } finally {
    savingSettings.value = false
  }
}

async function loadEvents() {
  eventsLoading.value = true
  try {
    events.value = await mchApi.webhookEvents()
  } finally {
    eventsLoading.value = false
  }
}

async function resend(row) {
  await mchApi.resendEvent(row.eventId)
  ElMessage.success('已重新排队投递')
  await loadEvents()
}

const currency = computed(() => profile.value?.settlementCurrency || '')
const canManageUser = computed(() => hasPerm('mch:user:manage'))

const funds = computed(() => {
  const o = overview.value || {}
  return [
    { label: '可用余额', value: o.availableMinor || 0, hint: '结算账户可动用' },
    { label: '冻结金额', value: o.frozenMinor || 0, hint: '提现在途 / 风控冻结' },
    { label: '待结算', value: o.pendingSettleMinor || 0, hint: '已收款未清算' },
    { label: '累计已打款', value: o.paidOutMinor || 0, hint: '已落到结算卡' }
  ]
})

const cardStatus = {
  PENDING: { text: '审核中', type: 'warning' },
  ACTIVE: { text: '已生效', type: 'success' },
  REJECTED: { text: '已驳回', type: 'danger' },
  DISABLED: { text: '已停用', type: 'info' }
}

const cardForm = reactive({ open: false, saving: false, bankName: '', accountName: '', accountNo: '' })

const userForm = reactive({ open: false, saving: false, username: '', realName: '', roleCode: '20003', password: '' })

async function load() {
  loading.value = true
  try {
    const [p, o, a, c, d] = await Promise.all([
      mchApi.profile(),
      mchApi.overview(),
      mchApi.accounts(),
      mchApi.settleCards(),
      mchApi.developer()
    ])
    profile.value = p
    overview.value = o
    accounts.value = a
    cards.value = c
    dev.value = d
    if (canManageUser.value) users.value = await mchApi.users()
    await Promise.all([loadSettings(), loadEvents()])
  } finally {
    loading.value = false
  }
}

onMounted(load)

function openCard() {
  cardForm.bankName = ''
  cardForm.accountName = profile.value?.name || ''
  cardForm.accountNo = ''
  cardForm.open = true
}

async function submitCard() {
  if (!cardForm.bankName.trim() || !cardForm.accountName.trim()) {
    ElMessage.warning('请填写开户银行与收款户名')
    return
  }
  cardForm.saving = true
  try {
    await mchApi.submitSettleCard({
      bankName: cardForm.bankName.trim(),
      accountName: cardForm.accountName.trim(),
      accountNo: cardForm.accountNo.trim()
    })
    ElMessage.success('已提交，等待平台审核')
    cardForm.open = false
    cards.value = await mchApi.settleCards()
  } finally {
    cardForm.saving = false
  }
}

function openUser() {
  userForm.username = ''
  userForm.realName = ''
  userForm.roleCode = '20003'
  userForm.password = ''
  userForm.open = true
}

async function submitUser() {
  userForm.saving = true
  try {
    await mchApi.createUser({
      username: userForm.username.trim(),
      realName: userForm.realName.trim(),
      roleCode: userForm.roleCode,
      password: userForm.password
    })
    ElMessage.success('子账号已创建')
    userForm.open = false
    users.value = await mchApi.users()
  } finally {
    userForm.saving = false
  }
}

async function toggleUser(row) {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  await mchApi.updateUserStatus(row.id, next)
  ElMessage.success(next === 'ACTIVE' ? '已启用' : '已停用')
  users.value = await mchApi.users()
}

async function resetPassword(row) {
  const { value } = await ElMessageBox.prompt(`为 ${row.realName}（${row.username}）设置新密码，至少 8 位`, '重置密码', {
    inputType: 'password',
    inputPattern: /^.{8,}$/,
    inputErrorMessage: '密码至少 8 位'
  })
  await mchApi.resetUserPassword(row.id, value)
  ElMessage.success('密码已重置')
}

async function saveWebhook() {
  dev.value = await mchApi.updateWebhook(dev.value.webhookUrl || '')
  ElMessage.success('回调地址已保存')
}

async function resetSecret() {
  await ElMessageBox.confirm('重置后旧密钥立即失效，商户服务端需同步更新。确定继续？', '重置 API 密钥', { type: 'warning' })
  dev.value = await mchApi.resetSecret()
  showSecret.value = true
  ElMessage.success('密钥已重置')
}

async function copy(text, label) {
  try {
    await navigator.clipboard.writeText(text || '')
    ElMessage.success(`${label}已复制`)
  } catch {
    ElMessage.warning('浏览器不允许自动复制，请手动选中')
  }
}
</script>

<template>
  <div v-loading="loading" class="page mch-page">
    <div class="page-head">
      <div>
        <h2>账户与结算</h2>
              </div>
      <el-button v-if="tab === 'cards'" type="primary" @click="openCard">提交结算卡变更</el-button>
      <el-button v-if="tab === 'users'" type="primary" @click="openUser">新增子账号</el-button>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="账户信息" name="account">
        <div class="panel">
          <div class="panel-title">
            <h3>商户档案</h3>
                      </div>
          <div class="fund-grid">
            <div v-for="f in funds" :key="f.label" class="fund">
              <span>{{ f.label }}</span>
              <b>{{ money(f.value, currency) }}</b>
              <em>{{ f.hint }}</em>
            </div>
          </div>
        </div>

        <div class="panel">
          <div class="panel-title"><h3>账户信息</h3></div>
          <el-descriptions :column="3" border size="small">
            <el-descriptions-item label="商户号">
              <span class="mono">{{ profile?.merchantNo || '-' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="商户名称">{{ profile?.name || '-' }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="profile?.status === 'ACTIVE' ? 'success' : 'info'" size="small">
                {{ profile?.status === 'ACTIVE' ? '正常' : (profile?.status || '-') }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="所在国家">{{ profile?.country || '-' }}</el-descriptions-item>
            <el-descriptions-item label="结算币种">{{ currency || '-' }}</el-descriptions-item>
            <el-descriptions-item label="行业类别">{{ mccText(profile?.mcc) }}</el-descriptions-item>
            <el-descriptions-item label="费率">
              {{ profile ? (profile.feeRateBps / 100).toFixed(2) + '%' : '-' }}
              <span v-if="profile?.fixedFeeMinor" class="muted">
                + {{ money(profile.fixedFeeMinor, currency) }} / 笔
              </span>
            </el-descriptions-item>
            <el-descriptions-item label="风险等级">{{ riskText(profile?.riskLevel) }}</el-descriptions-item>
            <el-descriptions-item label="保证金">
              {{ profile ? (profile.reserveRateBps ? (profile.reserveRateBps / 100).toFixed(2) + '%，留存 ' + profile.reserveHoldDays + ' 天' : '无需留存') : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="进件时间">{{ time(profile?.createdAt) }}</el-descriptions-item>
            <el-descriptions-item label="当前登录账号">
              {{ auth.user?.realName || '-' }}（{{ auth.user?.username || '-' }}）
            </el-descriptions-item>
            <el-descriptions-item label="结算卡">
              {{ cards.find(c => c.status === 'ACTIVE')?.bankName || '未配置' }}
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div class="panel">
          <div class="panel-title">
            <h3>结算账户</h3>
            </div>
          <el-table :data="accounts" size="small" stripe>
            <el-table-column label="账户号" min-width="190">
              <template #default="{ row }"><span class="mono">{{ row.accountNo }}</span></template>
            </el-table-column>
            <el-table-column label="币种" width="90">
              <template #default="{ row }">{{ row.currency }}</template>
            </el-table-column>
            <el-table-column label="可用余额" width="160" align="right">
              <template #default="{ row }">{{ money(row.availableMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="冻结" width="150" align="right">
              <template #default="{ row }">{{ money(row.frozenMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
                  {{ row.status === 'ACTIVE' ? '正常' : row.status }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="!accounts.length" class="empty">暂无结算账户</div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="结算卡" name="cards">
        <div class="panel">
          <div class="panel-title">
            <h3>提现结算卡</h3>
            </div>
          <el-table :data="cards" size="small" stripe>
            <el-table-column label="开户银行" min-width="170" prop="bankName" show-overflow-tooltip />
            <el-table-column label="收款户名" min-width="150" prop="accountName" show-overflow-tooltip />
            <el-table-column label="卡号" width="150">
              <template #default="{ row }"><span class="mono">{{ row.accountNoMasked }}</span></template>
            </el-table-column>
            <el-table-column label="币种" width="70" prop="currency" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="cardStatus[row.status]?.type || 'info'" size="small">
                  {{ cardStatus[row.status]?.text || row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="提交时间" width="150">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="审核说明" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ row.reviewNote || '-' }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!cards.length" class="empty">暂无结算卡</div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="结算设置" name="settings">
        <div class="panel">
          <div class="panel-title">
            <h3>结算周期与打款</h3>
            </div>
          <el-form v-if="settings" label-width="120px" class="settings-form">
            <el-form-item label="结算周期">
              <el-radio-group v-model="settingsForm.settleCycle">
                <el-radio-button value="T1">T+1 次日</el-radio-button>
                <el-radio-button value="T3">T+3 三日</el-radio-button>
                <el-radio-button value="WEEKLY">每周固定日</el-radio-button>
              </el-radio-group>
              <div class="form-hint">当前生效：{{ CYCLE_TEXT[settings.settleCycle] || settings.settleCycle }}</div>
            </el-form-item>
            <el-form-item label="自动打款">
              <el-switch v-model="settingsForm.autoPayout" />
            </el-form-item>
            <el-form-item label="起结金额">
              <el-input-number
                v-model="settingsForm.minPayout"
                :min="0"
                :precision="decimals(currency)"
                :step="10"
                controls-position="right"
                style="width: 220px"
              />
              <span class="unit">{{ currency }}</span>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="savingSettings" @click="saveSettings">保存设置</el-button>
            </el-form-item>
          </el-form>
          <div v-else class="empty">加载中…</div>
        </div>
      </el-tab-pane>

      <el-tab-pane v-if="canManageUser" label="子账号" name="users">
        <div class="panel">
          <div class="panel-title">
            <h3>子账号</h3>
            </div>
          <el-table :data="users" size="small" stripe>
            <el-table-column label="登录名" width="130">
              <template #default="{ row }"><span class="mono">{{ row.username }}</span></template>
            </el-table-column>
            <el-table-column label="姓名" width="100" prop="realName" />
            <el-table-column label="角色" min-width="130" prop="roleName" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
                  {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最近登录" width="150">
              <template #default="{ row }">{{ row.lastLoginAt ? time(row.lastLoginAt) : '从未登录' }}</template>
            </el-table-column>
            <el-table-column label="创建时间" width="150">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="160" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="resetPassword(row)">重置密码</el-button>
                <el-button v-if="row.username !== auth.user?.username" link
                           :type="row.status === 'ACTIVE' ? 'danger' : 'primary'" size="small" @click="toggleUser(row)">
                  {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
                </el-button>
                <span v-else class="muted" style="font-size: 12px">当前账号</span>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="开发者" name="dev">
        <div class="panel">
          <div class="panel-title">
            <h3>API 凭据</h3>
            </div>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="应用号（appId）">
              <span class="mono">{{ dev?.appId || '-' }}</span>
              <el-button link type="primary" size="small" @click="copy(dev?.appId, '应用号')">复制</el-button>
            </el-descriptions-item>
            <el-descriptions-item label="API 密钥">
              <span class="mono">{{ showSecret ? dev?.apiSecret : '••••••••••••••••••••' }}</span>
              <el-button link type="primary" size="small" @click="showSecret = !showSecret">
                {{ showSecret ? '隐藏' : '显示' }}
              </el-button>
              <el-button link type="primary" size="small" @click="copy(dev?.apiSecret, '密钥')">复制</el-button>
              <el-button link type="danger" size="small" @click="resetSecret">重置</el-button>
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div class="panel">
          <div class="panel-title">
            <h3>接口接入</h3>
            <el-button link type="primary" size="small" @click="copy(orderSnippet, '示例代码')">复制示例</el-button>
          </div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="下单地址">
              <span class="mono">POST /openapi/chaipay/trade/precreate</span>
            </el-descriptions-item>
            <el-descriptions-item label="提交方式">
              <span class="mono">x-www-form-urlencoded</span>
            </el-descriptions-item>
            <el-descriptions-item label="签名算法">
              <span class="mono">RSA2 / SHA256withRSA</span>
            </el-descriptions-item>
            <el-descriptions-item label="成功判定">
              <span class="mono">code = 10000</span>
            </el-descriptions-item>
          </el-descriptions>

          <el-table :data="apiParams" size="small" stripe class="api-table">
            <el-table-column label="参数" width="150">
              <template #default="{ row }"><span class="mono">{{ row.name }}</span></template>
            </el-table-column>
            <el-table-column prop="required" label="必填" width="70" align="center" />
            <el-table-column prop="desc" label="说明" min-width="320" />
          </el-table>

          <pre class="code-block">{{ orderSnippet }}</pre>
          <div class="form-hint">
            查单、关单、退款同一套签名规则，method 分别为 chaipay.trade.query / chaipay.trade.close /
            chaipay.trade.refund。退款另需 out_request_no 做幂等，重复提交不会多退。
          </div>
        </div>

        <div class="panel">
          <div class="panel-title">
            <h3>异步通知</h3>
            </div>
          <div v-if="dev" class="webhook">
            <el-input v-model="dev.webhookUrl" placeholder="https://your-domain.com/chaipay/notify" clearable />
            <el-button type="primary" @click="saveWebhook">保存</el-button>
          </div>
          <div v-else class="muted">加载中…</div>
          <pre class="code-block">{{ notifySnippet }}</pre>
          <div class="form-hint">
            支付成功、退款完成等事件按此格式推送，失败按指数退避重试。验签通过后再处理业务，并按 eventId 去重；
            投递结果见下方记录表，失败的可直接重发。
          </div>
        </div>

        <div class="panel">
          <div class="panel-title">
            <h3>通知投递记录</h3>
            <el-button link type="primary" size="small" @click="loadEvents">刷新</el-button>
          </div>
          <el-table v-loading="eventsLoading" :data="events" size="small" stripe>
            <el-table-column label="事件类型" min-width="170">
              <template #default="{ row }"><span class="mono">{{ row.eventType }}</span></template>
            </el-table-column>
            <el-table-column label="关联单号" min-width="200" show-overflow-tooltip>
              <template #default="{ row }"><span class="mono">{{ row.refNo }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="EVENT_STATUS[row.status]?.type || 'info'" size="small">
                  {{ EVENT_STATUS[row.status]?.text || row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="重试" width="70" align="right">
              <template #default="{ row }">{{ row.retryCount }}</template>
            </el-table-column>
            <el-table-column label="产生时间" width="150">
              <template #default="{ row }"><span class="nowrap">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column label="投递时间" width="150">
              <template #default="{ row }"><span class="nowrap">{{ row.sentAt ? time(row.sentAt) : '-' }}</span></template>
            </el-table-column>
            <el-table-column label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="resend(row)">重发</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="!events.length && !eventsLoading" class="empty">暂无事件</div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="cardForm.open" title="提交结算卡变更" width="480px">
      <el-form label-width="90px">
        <el-form-item label="开户银行" required>
          <el-input v-model="cardForm.bankName" placeholder="如 JPMorgan Chase Bank, N.A." />
        </el-form-item>
        <el-form-item label="收款户名" required>
          <el-input v-model="cardForm.accountName" />
        </el-form-item>
        <el-form-item label="银行账号" required>
          <el-input v-model="cardForm.accountNo" placeholder="至少 8 位，提交后只显示后四位" />
        </el-form-item>
        <el-form-item label="结算币种">
          <el-input :model-value="currency" disabled />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cardForm.open = false">取消</el-button>
        <el-button type="primary" :loading="cardForm.saving" @click="submitCard">提交审核</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="userForm.open" title="新增子账号" width="480px">
      <el-form label-width="90px">
        <el-form-item label="登录名" required>
          <el-input v-model="userForm.username" placeholder="4~40 位字母、数字或下划线" />
        </el-form-item>
        <el-form-item label="姓名" required>
          <el-input v-model="userForm.realName" />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="userForm.roleCode" style="width: 100%">
            <el-option label="商户管理员（全部权限）" value="20001" />
            <el-option label="商户财务（退款、账单）" value="20002" />
            <el-option label="商户对账只读（只看不改）" value="20003" />
          </el-select>
        </el-form-item>
        <el-form-item label="初始密码" required>
          <el-input v-model="userForm.password" type="password" show-password placeholder="至少 8 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="userForm.open = false">取消</el-button>
        <el-button type="primary" :loading="userForm.saving" @click="submitUser">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.fund-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1px;
  background: var(--his-line);
  border: 1px solid var(--his-line);
  border-radius: 8px;
  overflow: hidden;
}

.fund {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  background: #fff;
}

.fund span {
  font-size: 12.5px;
  color: var(--his-muted);
}

.fund b {
  font-size: 18px;
  color: #134b77;
  font-variant-numeric: tabular-nums;
  word-break: break-all;
}

.fund em {
  font-style: normal;
  font-size: 11.5px;
  color: #93a9bc;
}

.empty {
  padding: 22px;
  text-align: center;
  color: var(--his-muted);
  font-size: 13px;
}

.webhook {
  display: flex;
  gap: 10px;
  max-width: 720px;
}

.api-table {
  margin-top: 12px;
}

.code-block {
  margin: 12px 0 0;
  padding: 14px 16px;
  background: #f7f9fb;
  border: 1px solid var(--his-line);
  border-radius: 8px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.75;
  color: #1f2937;
  white-space: pre;
  overflow-x: auto;
}

.settings-form {
  max-width: 760px;
  padding-top: 4px;
}

.form-hint {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--his-muted);
}

.unit {
  margin-left: 8px;
  font-size: 12.5px;
  color: var(--his-muted);
}

.nowrap {
  white-space: nowrap;
}

@media (max-width: 1100px) {
  .fund-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>