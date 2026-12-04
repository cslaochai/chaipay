<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import accountApi from '@/api/account'
import { amount, decimals, statusText, statusType, time } from '@/lib/format'

const accounts = ref([])
const selected = ref(null)
const txns = ref([])
const recharges = ref([])
const withdraws = ref([])
const recon = ref(null)
const loading = reactive({ accounts: false, txns: false, orders: false, recon: false })
const busy = ref(false)
const tab = ref('accounts')

const accountDialog = reactive({ open: false, form: { ownerType: 'BUYER', ownerId: '', ownerName: '', currency: 'CNY' } })
const rechargeDialog = reactive({ open: false, form: { amount: 50, channel: 'BANK_SIM' } })
const withdrawDialog = reactive({ open: false, form: { amount: 20, bankCardNo: '6222020200123456' } })
const simDialog = reactive({ open: false, title: '', result: null })

/** 金额输入一律按「元」收，提交时统一换算成分，避免各处各自 Math.round */
function toMinor(yuan, currency = 'CNY') {
  return Math.round(Number(yuan) * Math.pow(10, decimals(currency)))
}

const TxnBiz = {
  RECHARGE: '充值入金',
  PAY: '余额支付',
  FREEZE: '冻结',
  UNFREEZE: '解冻',
  WITHDRAW: '提现出款',
  WITHDRAW_REFUND: '出款失败退回',
  WITHDRAW_FEE: '提现手续费'
}

const totalBalance = computed(() => accounts.value.reduce((s, a) => s + a.availableMinor + a.frozenMinor, 0))

async function loadAccounts() {
  loading.accounts = true
  try {
    accounts.value = await accountApi.accounts()
    if (!selected.value && accounts.value.length) {
      await pick(accounts.value[0])
    } else if (selected.value) {
      selected.value = accounts.value.find((a) => a.accountNo === selected.value.accountNo) || selected.value
    }
  } finally {
    loading.accounts = false
  }
}

async function pick(row) {
  selected.value = row
  await Promise.all([loadTxns(), loadOrders()])
}

async function loadTxns() {
  if (!selected.value) return
  loading.txns = true
  try {
    txns.value = await accountApi.txns(selected.value.accountNo, 40)
  } finally {
    loading.txns = false
  }
}

async function loadOrders() {
  if (!selected.value) return
  loading.orders = true
  try {
    const [r, w] = await Promise.all([
      accountApi.recharges(selected.value.accountNo, 30),
      accountApi.withdraws(selected.value.accountNo, 30)
    ])
    recharges.value = r
    withdraws.value = w
  } finally {
    loading.orders = false
  }
}

async function loadRecon() {
  loading.recon = true
  try {
    recon.value = await accountApi.recon()
  } finally {
    loading.recon = false
  }
}

async function doOpen() {
  const f = accountDialog.form
  if (!f.ownerId || !f.ownerName) {
    ElMessage.warning('主体编号和名称都要填')
    return
  }
  busy.value = true
  try {
    const acc = await accountApi.open({ ...f })
    accountDialog.open = false
    await loadAccounts()
    await pick(accounts.value.find((a) => a.accountNo === acc.accountNo) || acc)
    ElMessage.success('开户成功：' + acc.accountNo)
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

async function doRecharge() {
  if (!selected.value) return
  busy.value = true
  try {
    const order = await accountApi.createRecharge({
      accountNo: selected.value.accountNo,
      amountMinor: toMinor(rechargeDialog.form.amount, selected.value.currency),
      channel: rechargeDialog.form.channel
    })
    rechargeDialog.open = false
    tab.value = 'recharge'
    await loadOrders()
    ElMessage.success('充值单已创建：' + order.rechargeNo + '，再点「模拟到账」完成入金')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

/** 模拟渠道回调。重复点一次就能看到幂等：状态还是 SUCCESS，余额不再增加 */
async function confirmRecharge(row) {
  busy.value = true
  try {
    await accountApi.confirmRecharge(row.rechargeNo, row.channelTxnNo || 'SIM-' + row.rechargeNo)
    await Promise.all([loadAccounts(), loadOrders(), loadTxns()])
    ElMessage.success('已入账（重复触发不会二次加钱）')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

async function closeRecharge(row) {
  try {
    await ElMessageBox.confirm('关单后这笔充值不能再入账，确认？', '关闭充值单', { type: 'warning' })
  } catch {
    return
  }
  busy.value = true
  try {
    await accountApi.closeRecharge(row.rechargeNo, '人工关单')
    await loadOrders()
    ElMessage.success('已关单')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

async function doWithdraw() {
  if (!selected.value) return
  busy.value = true
  try {
    const order = await accountApi.applyWithdraw({
      accountNo: selected.value.accountNo,
      amountMinor: toMinor(withdrawDialog.form.amount, selected.value.currency),
      bankCardNo: withdrawDialog.form.bankCardNo
    })
    withdrawDialog.open = false
    tab.value = 'withdraw'
    await Promise.all([loadAccounts(), loadOrders(), loadTxns()])
    ElMessage.success('提现已受理 ' + order.withdrawNo + '，本金冻结中，等银行回执')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

async function settleWithdraw(row) {
  busy.value = true
  try {
    await accountApi.settleWithdraw(row.withdrawNo)
    await Promise.all([loadAccounts(), loadOrders(), loadTxns()])
    ElMessage.success('出款成功，冻结已销账')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

async function failWithdraw(row) {
  busy.value = true
  try {
    await accountApi.failWithdraw(row.withdrawNo, '演示：银行退票')
    await Promise.all([loadAccounts(), loadOrders(), loadTxns()])
    ElMessage.success('出款失败，本金和手续费已退回可用')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

/** 场景剧本：结果用弹窗展示关键数字，面试时直接指着这些数字讲 */
async function runScene(scene, title) {
  busy.value = true
  try {
    const result = await accountApi.sim(scene, scene === 'seed' ? { count: 5, amountMinor: 5000 } : {})
    simDialog.title = title
    simDialog.result = result
    simDialog.open = true
    await Promise.all([loadAccounts(), loadRecon()])
    if (selected.value) await Promise.all([loadTxns(), loadOrders()])
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  await loadAccounts()
  await loadRecon()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>支付账户</h2>
        <div class="sub">
          钱包余额、充值入金、冻结解冻、余额支付、提现出款。余额的当前值只是缓存，流水和账本才是账；
          每一次资金变动都同时写账户流水与双分录账本。
        </div>
      </div>
      <div class="toolbar">
        <el-dropdown size="small" trigger="click">
          <el-button size="small" type="primary" plain :loading="busy">场景剧本</el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="runScene('seed', '造数：批量开户并充值')">造数：开户 + 充值</el-dropdown-item>
              <el-dropdown-item @click="runScene('race', '并发扣款：余额只够 10 笔，同时发 12 笔')">并发扣款</el-dropdown-item>
              <el-dropdown-item @click="runScene('replay', '回调重放：同一笔充值确认 5 次，同一订单支付 3 次')">回调重放</el-dropdown-item>
              <el-dropdown-item @click="runScene('withdraw-fail', '提现失败：银行退票，本金与手续费回退')">提现失败退回</el-dropdown-item>
              <el-dropdown-item @click="runScene('withdraw-ok', '提现成功：受理后出款销账')">提现出款成功</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-button size="small" @click="accountDialog.open = true">开户</el-button>
        <el-button size="small" :loading="loading.accounts" @click="loadAccounts">刷新</el-button>
      </div>
    </div>

    <el-row :gutter="12">
      <el-col :span="10">
        <div class="panel">
          <div class="panel-title">
            <h3>账户</h3>
            <span class="hint">共 {{ accounts.length }} 户，余额合计 {{ amount(totalBalance, 'CNY') }} 元</span>
          </div>
          <el-table :data="accounts" size="small" height="520" highlight-current-row @row-click="pick">
            <el-table-column label="账户号" width="180">
              <template #default="{ row }"><span class="mono">{{ row.accountNo }}</span></template>
            </el-table-column>
            <el-table-column label="主体" min-width="130">
              <template #default="{ row }">
                {{ row.ownerName }}
                <div class="muted">{{ row.ownerType }} · {{ row.ownerId }}</div>
              </template>
            </el-table-column>
            <el-table-column label="可用 / 冻结" width="130" align="right">
              <template #default="{ row }">
                {{ amount(row.availableMinor, row.currency) }}
                <span class="muted">/ {{ amount(row.frozenMinor, row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="86">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)" effect="plain">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-col>

      <el-col :span="14">
        <div class="panel">
          <div class="panel-title">
            <h3>{{ selected ? selected.ownerName + ' · ' + selected.accountNo : '账户详情' }}</h3>
            <div class="toolbar" v-if="selected">
              <el-button size="small" @click="rechargeDialog.open = true">充值</el-button>
              <el-button size="small" @click="withdrawDialog.open = true">提现</el-button>
            </div>
          </div>

          <div v-if="!selected" class="muted" style="padding: 16px 0">左侧选一个账户，或先用「造数」铺一批。</div>

          <template v-else>
            <div class="stat-row">
              <div class="stat">
                <div class="label">可用余额</div>
                <div class="value">{{ amount(selected.availableMinor, selected.currency) }}</div>
              </div>
              <div class="stat">
                <div class="label">冻结</div>
                <div class="value">{{ amount(selected.frozenMinor, selected.currency) }}</div>
              </div>
              <div class="stat">
                <div class="label">单笔限额</div>
                <div class="value">{{ selected.singleLimitMinor ? amount(selected.singleLimitMinor, selected.currency) : '不限' }}</div>
              </div>
              <div class="stat">
                <div class="label">日累计限额</div>
                <div class="value">{{ selected.dailyLimitMinor ? amount(selected.dailyLimitMinor, selected.currency) : '不限' }}</div>
              </div>
            </div>

            <el-tabs v-model="tab" class="tabs">
              <el-tab-pane label="账户流水" name="accounts">
                <el-table :data="txns" size="small" height="380">
                  <el-table-column label="流水号" width="170">
                    <template #default="{ row }"><span class="mono">{{ row.txnNo }}</span></template>
                  </el-table-column>
                  <el-table-column label="业务" width="110">
                    <template #default="{ row }">{{ TxnBiz[row.bizType] || row.bizType }}</template>
                  </el-table-column>
                  <el-table-column label="方向" width="70">
                    <template #default="{ row }">
                      <el-tag size="small" :type="row.direction === 'IN' ? 'success' : 'warning'" effect="plain">
                        {{ row.direction === 'IN' ? '入' : '出' }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="金额" width="100" align="right">
                    <template #default="{ row }">{{ amount(row.amountMinor, selected.currency) }}</template>
                  </el-table-column>
                  <el-table-column label="变动后 可用/冻结" width="130" align="right">
                    <template #default="{ row }">
                      {{ amount(row.availableAfterMinor, selected.currency) }} /
                      {{ amount(row.frozenAfterMinor, selected.currency) }}
                    </template>
                  </el-table-column>
                  <el-table-column label="业务单号" min-width="170">
                    <template #default="{ row }"><span class="mono">{{ row.bizNo }}</span></template>
                  </el-table-column>
                  <el-table-column label="时间" width="150">
                    <template #default="{ row }">{{ time(row.createdAt) }}</template>
                  </el-table-column>
                </el-table>
              </el-tab-pane>

              <el-tab-pane label="充值单" name="recharge">
                <el-table :data="recharges" size="small" height="380">
                  <el-table-column label="充值单号" width="180">
                    <template #default="{ row }"><span class="mono">{{ row.rechargeNo }}</span></template>
                  </el-table-column>
                  <el-table-column label="金额" width="90" align="right">
                    <template #default="{ row }">{{ amount(row.amountMinor, row.currency) }}</template>
                  </el-table-column>
                  <el-table-column label="渠道" width="110">
                    <template #default="{ row }">{{ row.channel }}</template>
                  </el-table-column>
                  <el-table-column label="状态" width="90">
                    <template #default="{ row }">
                      <el-tag size="small" :type="statusType(row.status)" effect="plain">{{ statusText(row.status) }}</el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="过期时间" width="150">
                    <template #default="{ row }">{{ time(row.expireAt) }}</template>
                  </el-table-column>
                  <el-table-column label="渠道流水" min-width="150">
                    <template #default="{ row }"><span class="mono">{{ row.channelTxnNo || '-' }}</span></template>
                  </el-table-column>
                  <el-table-column label="操作" width="160" fixed="right">
                    <template #default="{ row }">
                      <el-button size="small" link type="primary" :disabled="row.status !== 'PENDING'"
                        @click="confirmRecharge(row)">模拟到账</el-button>
                      <el-button size="small" link :disabled="row.status !== 'PENDING'"
                        @click="closeRecharge(row)">关单</el-button>
                    </template>
                  </el-table-column>
                </el-table>
              </el-tab-pane>

              <el-tab-pane label="提现单" name="withdraw">
                <el-table :data="withdraws" size="small" height="380">
                  <el-table-column label="提现单号" width="180">
                    <template #default="{ row }"><span class="mono">{{ row.withdrawNo }}</span></template>
                  </el-table-column>
                  <el-table-column label="本金" width="90" align="right">
                    <template #default="{ row }">{{ amount(row.amountMinor, row.currency) }}</template>
                  </el-table-column>
                  <el-table-column label="手续费" width="90" align="right">
                    <template #default="{ row }">{{ amount(row.feeMinor, row.currency) }}</template>
                  </el-table-column>
                  <el-table-column label="状态" width="100">
                    <template #default="{ row }">
                      <el-tag size="small" :type="statusType(row.status)" effect="plain">{{ statusText(row.status) }}</el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="预计到账" width="110">
                    <template #default="{ row }">{{ row.arriveDate }}</template>
                  </el-table-column>
                  <el-table-column label="操作" width="170" fixed="right">
                    <template #default="{ row }">
                      <el-button size="small" link type="primary" :disabled="row.status !== 'APPLIED'"
                        @click="settleWithdraw(row)">出款成功</el-button>
                      <el-button size="small" link type="danger" :disabled="row.status !== 'APPLIED'"
                        @click="failWithdraw(row)">出款失败</el-button>
                    </template>
                  </el-table-column>
                </el-table>
              </el-tab-pane>
            </el-tabs>
          </template>
        </div>
      </el-col>
    </el-row>

    <div class="panel" style="margin-top: 12px">
      <div class="panel-title">
        <h3>账户对账</h3>
        <div class="toolbar">
          <el-tag v-if="recon" size="small" :type="recon.balanced ? 'success' : 'danger'" effect="plain">
            {{ recon.balanced ? '四面全平' : '存在差异' }}
          </el-tag>
          <el-button size="small" :loading="loading.recon" @click="loadRecon">重新核对</el-button>
        </div>
      </div>

      <div v-if="recon" class="recon-grid">
        <div class="recon-cell">
          <div class="label">账户余额合计</div>
          <div class="value">{{ amount(recon.summary.accountTotalMinor, 'CNY') }}</div>
          <div class="muted">余额 = 流水净额（逐户核对）</div>
        </div>
        <div class="recon-cell">
          <div class="label">账本负债合计</div>
          <div class="value">{{ amount(recon.summary.ledgerLiabilityMinor, 'CNY') }}</div>
          <div class="muted">业务账 vs 会计账，应一致</div>
        </div>
        <div class="recon-cell">
          <div class="label">备付金（模拟银行）</div>
          <div class="value">{{ amount(recon.summary.bankAssetMinor, 'CNY') }}</div>
          <div class="muted">用户钱 + 手续费收入 = 银行池</div>
        </div>
        <div class="recon-cell">
          <div class="label">手续费收入</div>
          <div class="value">{{ amount(recon.summary.feeRevenueMinor, 'CNY') }}</div>
          <div class="muted">提现受理时确认，失败冲回</div>
        </div>
        <div class="recon-cell">
          <div class="label">充值单 vs 入金流水</div>
          <div class="value">
            {{ amount(recon.summary.rechargeSuccessMinor, 'CNY') }} / {{ amount(recon.summary.rechargeTxnMinor, 'CNY') }}
          </div>
          <div class="muted">成功单金额 / 流水合计</div>
        </div>
        <div class="recon-cell">
          <div class="label">提现单 vs 出款流水</div>
          <div class="value">
            {{ amount(recon.summary.withdrawSuccessMinor, 'CNY') }} / {{ amount(recon.summary.withdrawTxnMinor, 'CNY') }}
          </div>
          <div class="muted">成功单金额 / 流水合计</div>
        </div>
      </div>

      <el-table v-if="recon && recon.mismatches.length" :data="recon.mismatches" size="small" style="margin-top: 10px">
        <el-table-column label="账户" width="180">
          <template #default="{ row }"><span class="mono">{{ row.accountNo }}</span></template>
        </el-table-column>
        <el-table-column label="主体" min-width="120">
          <template #default="{ row }">{{ row.ownerName }}</template>
        </el-table-column>
        <el-table-column label="账户余额" width="110" align="right">
          <template #default="{ row }">{{ amount(row.accountTotalMinor, 'CNY') }}</template>
        </el-table-column>
        <el-table-column label="流水净额" width="110" align="right">
          <template #default="{ row }">{{ amount(row.txnNetMinor, 'CNY') }}</template>
        </el-table-column>
        <el-table-column label="账本余额" width="110" align="right">
          <template #default="{ row }">{{ amount(row.ledgerMinor, 'CNY') }}</template>
        </el-table-column>
        <el-table-column label="差异说明" min-width="160" prop="note" />
      </el-table>
      <div v-else-if="recon" class="muted" style="margin-top: 10px">
        没有差异记录。差异一旦出现，先看这笔账户的流水，再比对 ledger_entry 里同一 ref_no 的分录，最后才怀疑余额字段。
      </div>
    </div>

    <el-dialog v-model="accountDialog.open" title="开立支付账户" width="460px">
      <el-form label-width="90px" size="small">
        <el-form-item label="主体类型">
          <el-select v-model="accountDialog.form.ownerType" style="width: 100%">
            <el-option label="买家钱包" value="BUYER" />
            <el-option label="商户结算" value="MERCHANT" />
            <el-option label="平台待清算" value="PLATFORM" />
          </el-select>
        </el-form-item>
        <el-form-item label="主体编号">
          <el-input v-model="accountDialog.form.ownerId" placeholder="患者号 / 商户号" />
        </el-form-item>
        <el-form-item label="主体名称">
          <el-input v-model="accountDialog.form.ownerName" />
        </el-form-item>
        <el-form-item label="币种">
          <el-select v-model="accountDialog.form.currency" style="width: 100%">
            <el-option v-for="c in ['CNY', 'USD', 'HKD', 'EUR']" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
      </el-form>
      <div class="muted">同一主体同币种重复开户会直接返回已有账户，不会生成两个户。</div>
      <template #footer>
        <el-button size="small" @click="accountDialog.open = false">取消</el-button>
        <el-button size="small" type="primary" :loading="busy" @click="doOpen">开户</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rechargeDialog.open" title="发起充值" width="440px">
      <el-form label-width="90px" size="small">
        <el-form-item label="充值金额">
          <el-input v-model.number="rechargeDialog.form.amount" type="number" min="0.01">
            <template #append>元</template>
          </el-input>
        </el-form-item>
        <el-form-item label="渠道">
          <el-select v-model="rechargeDialog.form.channel" style="width: 100%">
            <el-option label="模拟银行转账" value="BANK_SIM" />
            <el-option label="模拟快捷支付" value="CARD_SIM" />
            <el-option label="运营补单" value="ADMIN" />
          </el-select>
        </el-form-item>
      </el-form>
      <div class="muted">创建后只是 PENDING 单据，钱没到；点「模拟到账」才真正入金。30 分钟未到账自动关单。</div>
      <template #footer>
        <el-button size="small" @click="rechargeDialog.open = false">取消</el-button>
        <el-button size="small" type="primary" :loading="busy" @click="doRecharge">创建充值单</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="withdrawDialog.open" title="发起提现" width="440px">
      <el-form label-width="90px" size="small">
        <el-form-item label="提现金额">
          <el-input v-model.number="withdrawDialog.form.amount" type="number" min="0.01">
            <template #append>元</template>
          </el-input>
        </el-form-item>
        <el-form-item label="收款卡号">
          <el-input v-model="withdrawDialog.form.bankCardNo" />
        </el-form-item>
      </el-form>
      <div class="muted">手续费按 0.05%、最低 2 分收取，受理时先确认收入；出款失败连手续费一起退回。</div>
      <template #footer>
        <el-button size="small" @click="withdrawDialog.open = false">取消</el-button>
        <el-button size="small" type="primary" :loading="busy" @click="doWithdraw">受理提现</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="simDialog.open" :title="simDialog.title" width="560px">
      <pre class="sim-result">{{ JSON.stringify(simDialog.result, null, 2) }}</pre>
      <template #footer>
        <el-button size="small" type="primary" @click="simDialog.open = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-bottom: 6px;
}

.stat {
  padding: 10px 12px;
  background: #f6f8fb;
  border: 1px solid var(--line);
  border-radius: 6px;
}

.stat .label {
  font-size: 12px;
  color: var(--muted);
}

.stat .value {
  margin-top: 4px;
  font-size: 18px;
  font-weight: 600;
}

.recon-grid {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 10px;
}

.recon-cell {
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #fbfcfe;
}

.recon-cell .label {
  font-size: 12px;
  color: var(--muted);
}

.recon-cell .value {
  margin-top: 4px;
  font-size: 16px;
  font-weight: 600;
}

.recon-cell .muted {
  margin-top: 4px;
  font-size: 11px;
}

.sim-result {
  margin: 0;
  padding: 12px;
  background: #0b1220;
  color: #c9d6ea;
  border-radius: 6px;
  font-size: 12px;
  max-height: 420px;
  overflow: auto;
}
</style>
