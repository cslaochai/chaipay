<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import mchApi from '@/api/mch'
import { auth, hasPerm } from '@/lib/auth'
import { decimals, mccText, money, notifyEventText, riskText, time } from '@/lib/format'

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
        <p class="sub">账户主档、结算卡、子账号与开发者配置；结算卡变更由平台审核后生效。</p>
      </div>
      <el-button v-if="tab === 'cards'" type="primary" @click="openCard">提交结算卡变更</el-button>
      <el-button v-if="tab === 'users'" type="primary" @click="openUser">新增子账号</el-button>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="账户信息" name="account">
        <div class="panel">
          <div class="panel-title">
            <h3>商户档案</h3>
            <span class="hint">主体信息变更请联系客户经理，费率由平台审批后生效</span>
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
            <span class="hint">一个币种一个账户，余额只增不减时请核对打款记录</span>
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
          <div v-if="!accounts.length" class="empty">尚未开通结算账户，请联系客户经理。</div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="结算卡" name="cards">
        <div class="panel">
          <div class="panel-title">
            <h3>提现结算卡</h3>
            <span class="hint">变更需平台核对户名后生效；审核期间旧卡仍正常打款</span>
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
          <div v-if="!cards.length" class="empty">还没有结算卡，点右上角提交一张。</div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="结算设置" name="settings">
        <div class="panel">
          <div class="panel-title">
            <h3>结算周期与打款</h3>
            <span class="hint">修改后对下一结算周期生效，已生成的结算单不回改</span>
          </div>
          <el-form v-if="settings" label-width="120px" class="settings-form">
            <el-form-item label="结算周期">
              <el-radio-group v-model="settingsForm.settleCycle">
                <el-radio-button value="T1">T+1 次日</el-radio-button>
                <el-radio-button value="T3">T+3 三日</el-radio-button>
                <el-radio-button value="WEEKLY">每周固定日</el-radio-button>
              </el-radio-group>
              <div class="form-hint">
                当前生效：{{ CYCLE_TEXT[settings.settleCycle] || settings.settleCycle }}；
                周期越短资金周转越快，费率与风险等级由平台评估。
              </div>
            </el-form-item>
            <el-form-item label="自动打款">
              <el-switch v-model="settingsForm.autoPayout" />
              <div class="form-hint">
                开启后每个结算周期结束自动把待结算余额打到结算卡；关闭后需客户经理手工出款。
              </div>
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
              <div class="form-hint">余额不足此金额时顺延到下一周期，避免小额打款被手续费吃掉。</div>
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
            <span class="hint">商户管理员可新增财务、对账账号；对账只读不能退款</span>
          </div>
          <el-table :data="users" size="small" stripe>
            <el-table-column label="登录名" width="130">
              <template #default="{ row }"><span class="mono">{{ row.username }}</span></template>
            </el-table-column>
            <el-table-column label="姓名" width="100" prop="realName" />
            <el-table-column label="角色" width="130" prop="roleName" />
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
            <span class="hint">演示环境明文展示；真实系统密钥只在创建时可见</span>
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
            <h3>异步通知</h3>
            <span class="hint">支付、退款结果推送到这个地址，需公网可访问</span>
          </div>
          <div v-if="dev" class="webhook">
            <el-input v-model="dev.webhookUrl" placeholder="https://your-domain.com/chaipay/notify" clearable />
            <el-button type="primary" @click="saveWebhook">保存</el-button>
          </div>
          <div v-else class="muted">加载中…</div>
        </div>

        <div class="panel">
          <div class="panel-title">
            <h3>通知投递记录</h3>
            <span class="hint">最近 30 条事件；失败或商户侧漏单时可手动重发，重发不会重复记账</span>
            <el-button link type="primary" size="small" @click="loadEvents">刷新</el-button>
          </div>
          <el-table v-loading="eventsLoading" :data="events" size="small" stripe>
            <el-table-column label="事件类型" min-width="170">
              <template #default="{ row }">{{ notifyEventText(row.eventType) }}</template>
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
          <div v-if="!events.length && !eventsLoading" class="empty">还没有产生事件，收到第一笔支付后会在这里看到。</div>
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
.mch-page {
  max-width: 1280px;
}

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