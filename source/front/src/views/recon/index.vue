<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessageBox, ElMessage } from 'element-plus'
import api from '@/api'
import { amount, statusText, statusType, time } from '@/lib/format'

const records = ref([])
const exceptions = ref([])
const summary = ref(null)
const loading = ref(false)
const running = ref(false)
const tab = ref('exception')

async function load() {
  loading.value = true
  try {
    records.value = await api.recon()
    exceptions.value = await api.reconExceptions()
  } finally {
    loading.value = false
  }
}

async function run() {
  running.value = true
  try {
    summary.value = await api.runRecon()
    await load()
    ElMessage.success('对账完成')
  } finally {
    running.value = false
  }
}

async function resolve(row) {
  const { value } = await ElMessageBox.prompt('填写核实结论（会写进 remark，不影响账上金额）', '处理对账差异', {
    confirmButtonText: '标记已处理',
    cancelButtonText: '取消',
    inputPlaceholder: '例如：渠道回单已核对，确认为渠道侧延迟入账'
  })
  await api.resolveRecon(row.reconId, value || '人工核实')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>对账</h2>
        <div class="sub">内部流水与渠道回单逐笔比对，差异只标记状态，绝不自动改写金额</div>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" :loading="running" @click="run">跑一次对账</el-button>
      </div>
    </div>

    <div v-if="summary" class="summary">
      <div class="s-item"><div class="lbl">内部笔数</div><div class="val">{{ summary.internalCount }}</div></div>
      <div class="s-item ok"><div class="lbl">匹配</div><div class="val">{{ summary.matched }}</div></div>
      <div class="s-item bad"><div class="lbl">金额不符</div><div class="val">{{ summary.amountMismatch }}</div></div>
      <div class="s-item warn"><div class="lbl">渠道缺单（短款）</div><div class="val">{{ summary.missingInChannel }}</div></div>
      <div class="s-item warn"><div class="lbl">内部缺单（长款）</div><div class="val">{{ summary.missingInternal }}</div></div>
    </div>

    <div class="panel">
      <el-tabs v-model="tab">
        <el-tab-pane :label="`待处理差异（${exceptions.length}）`" name="exception">
          <el-table :data="exceptions" size="small">
            <el-table-column prop="status" label="差异类型" width="140">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="channelCode" label="渠道" width="140" />
            <el-table-column prop="currency" label="币种" width="70" />
            <el-table-column prop="intentNo" label="intentNo" min-width="190" />
            <el-table-column label="内部金额" width="130" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.internalAmountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="渠道金额" width="130" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.channelAmountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="差额" width="120" align="right">
              <template #default="{ row }">
                <span class="num" :class="row.diffMinor === 0 ? '' : 'diff'">{{ amount(row.diffMinor, row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
            <el-table-column label="操作" width="100">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="resolve(row)">核实</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="!exceptions.length" class="hint">没有待处理差异</div>
        </el-tab-pane>

        <el-tab-pane :label="`全部记录（${records.length}）`" name="all">
          <el-table v-loading="loading" :data="records" size="small">
            <el-table-column prop="reconId" label="reconId" min-width="190" />
            <el-table-column prop="reconDate" label="对账日" width="110" />
            <el-table-column prop="channelCode" label="渠道" width="130" />
            <el-table-column prop="channelRef" label="渠道流水号" min-width="160" />
            <el-table-column label="内部/渠道" width="200" align="right">
              <template #default="{ row }">
                <span class="num">{{ amount(row.internalAmountMinor, row.currency) }} / {{ amount(row.channelAmountMinor, row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="130">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="生成时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<style scoped>
.summary {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 16px;
}

.s-item {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 14px 16px;
}

.s-item .lbl {
  font-size: 12px;
  color: var(--muted);
}

.s-item .val {
  font-size: 22px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
  margin-top: 4px;
}

.s-item.ok .val {
  color: var(--ok);
}

.s-item.bad .val {
  color: var(--bad);
}

.s-item.warn .val {
  color: var(--warn);
}

.diff {
  color: var(--bad);
}
</style>

