<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import { hasPerm } from '@/lib/auth'
import { percent, statusType, time, channelName, channelType, currencyText, countryText, codeList } from '@/lib/format'

const list = ref([])
const loading = ref(false)

/** 熔断是写操作：没 channel:edit 的人只看状态标签，不给开关 */
const canEditChannel = computed(() => hasPerm('channel:edit'))

const detail = reactive({ open: false, subject: '', subtitle: '', status: null, fields: [] })

function showDetail(row) {
  detail.subject = channelName(row.code, row.name)
  detail.subtitle = `${row.code} · ${channelType(row.type)}`
  detail.status = { text: row.status === 'ACTIVE' ? '启用' : '停用', type: statusType(row.status) }
  detail.fields = [
    { label: '通道名称', value: channelName(row.code, row.name) },
    { label: '通道编码', value: row.code, mono: true },
    { label: '通道类型', value: channelType(row.type) },
    { label: '支持币种', value: codeList(row.supportedCurrencies, currencyText) },
    { label: '支持国家', value: codeList(row.supportedCountries, countryText) },
    { label: '通道成本', value: `${row.costBps} bps`, mono: true },
    { label: '授权成功率', value: percent(row.authRate), mono: true },
    { label: '优先级', value: row.priority },
    { label: '状态', value: row.status === 'ACTIVE' ? '启用' : '停用' },
    { label: '熔断', value: row.circuitOpen ? '已熔断' : '正常' }
  ]
  detail.open = true
}

async function load() {
  loading.value = true
  try {
    list.value = await api.channels()
  } finally {
    loading.value = false
  }
}

async function toggleStatus(row) {
  await api.setChannelStatus(row.code, row.status === 'ACTIVE' ? 'DOWN' : 'ACTIVE')
  await load()
}

async function toggleCircuit(row) {
  await api.toggleCircuit(row.code, !row.circuitOpen)
  await load()
}

const strategies = [
  { name: 'BALANCED', desc: '均衡', auth: '45%', cost: '30%', priority: '25%' },
  { name: 'COST_FIRST', desc: '成本优先', auth: '15%', cost: '70%', priority: '15%' },
  { name: 'SUCCESS_RATE_FIRST', desc: '成功率优先', auth: '70%', cost: '15%', priority: '15%' },
  { name: 'PRIORITY_FIRST', desc: '优先级优先', auth: '15%', cost: '15%', priority: '70%' }
]

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>通道与路由</h2>
      </div>
      <div class="toolbar"><el-button :loading="loading" @click="load">刷新</el-button></div>
    </div>

    <el-card class="table-card mb-3" shadow="never">
      <div class="card-head">
        <h3>通道清单</h3>
        <span class="hint">共 {{ list.length }} 条通道</span>
      </div>
      <el-table v-loading="loading" :data="list" size="small" stripe>
        <el-table-column label="通道" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ channelName(row.code, row.name) }}</div>
            <div class="cell-sub">{{ row.code }} · {{ channelType(row.type) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="支持币种" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ codeList(row.supportedCurrencies, currencyText) }}</template>
        </el-table-column>
        <el-table-column label="支持国家" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ codeList(row.supportedCountries, countryText) }}</template>
        </el-table-column>
        <el-table-column label="成本" width="90" align="right">
          <template #default="{ row }"><span class="num">{{ row.costBps }} bps</span></template>
        </el-table-column>
        <el-table-column label="成功率" width="100" align="right">
          <template #default="{ row }"><span class="num">{{ percent(row.authRate) }}</span></template>
        </el-table-column>
        <el-table-column prop="priority" label="优先级" width="80" align="center" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ row.status === 'ACTIVE' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="熔断" width="90">
          <template #default="{ row }">
            <el-switch v-if="canEditChannel" :model-value="row.circuitOpen" size="small" @change="toggleCircuit(row)" />
            <el-tag v-else size="small" :type="row.circuitOpen ? 'danger' : 'info'" effect="plain">
              {{ row.circuitOpen ? '熔断' : '正常' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="150">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
            <el-button v-perm="'channel:edit'" link type="primary" size="small" @click="toggleStatus(row)">
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>路由策略权重</h3>
      </div>
      <el-table :data="strategies" size="small" stripe>
        <el-table-column label="策略" width="220">
          <template #default="{ row }">
            <div class="cell-main">{{ row.desc }}</div>
            <div class="cell-sub">{{ row.name }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="auth" label="成功率权重" align="right" />
        <el-table-column prop="cost" label="成本权重" align="right" />
        <el-table-column prop="priority" label="优先级权重" align="right" />
      </el-table>
    </el-card>

    <DetailDialog
      v-model="detail.open"
      title="通道详情"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="600px"
    />
  </div>
</template>

<style scoped>
.cell-main {
  font-size: 13px;
}

.cell-sub {
  font-size: 11px;
  color: var(--muted);
  margin-top: 2px;
}
</style>

