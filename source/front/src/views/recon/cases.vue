<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import reconApi from '@/api/recon'
import ops from '@/api/reconOps'
import { hasPerm } from '@/lib/auth'
import { money, time, statusType, statusText, channelName } from '@/lib/format'

const rows = ref([])
const loading = ref(false)
const active = ref(null)
const replies = ref([])
const draft = ref('')

async function load() {
  loading.value = true
  try {
    rows.value = await reconApi.exceptions()
  } finally {
    loading.value = false
  }
}

async function openCase(row) {
  active.value = row
  replies.value = await ops.replies(row.reconId)
}

async function submitReply() {
  if (!draft.value.trim()) return
  await ops.addReply(active.value.reconId, draft.value.trim())
  draft.value = ''
  replies.value = await ops.replies(active.value.reconId)
}

async function autoClose(row) {
  const res = await ops.autoClose(row.reconId)
  if (res.closed) {
    ElMessage.success(res.message)
    await load()
  } else {
    ElMessage.warning(res.message)
  }
}

async function resolve(row) {
  await reconApi.resolve(row.reconId, '人工核实后处理')
  ElMessage.success('已标记处理')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h2>差错工单</h2></div>
      <div class="toolbar"><el-button :loading="loading" @click="load">刷新</el-button></div>
    </div>

    <el-card shadow="never" class="mb-3">
      <div class="card-head">
        <span class="hint">未处理的差错一共 {{ rows.length }} 笔</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe highlight-current-row @row-click="openCase">
        <el-table-column prop="reconDate" label="对账日" width="110" />
        <el-table-column label="通道" min-width="170">
          <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
        </el-table-column>
        <el-table-column prop="channelRef" label="通道流水号" min-width="170" />
        <el-table-column label="内部" width="120">
          <template #default="{ row }">{{ money(row.internalAmountMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="渠道" width="120">
          <template #default="{ row }">{{ money(row.channelAmountMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="差额" width="110">
          <template #default="{ row }">
            <span :style="{ color: row.diffMinor ? '#d4380d' : 'inherit' }">{{ money(row.diffMinor, row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button v-if="hasPerm('recon:resolve')" link type="primary" @click.stop="autoClose(row)">容差核销</el-button>
            <el-button v-if="hasPerm('recon:resolve')" link @click.stop="resolve(row)">标记处理</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card v-if="active" shadow="never">
      <div class="card-head">
        <h3>工单 {{ active.reconId }}</h3>
        <span class="hint">差额 {{ money(active.diffMinor, active.currency) }} · {{ active.remark }}</span>
      </div>

      <el-timeline>
        <el-timeline-item v-for="r in replies" :key="r.replyNo" :timestamp="time(r.repliedAt)" placement="top">
          <div><strong>{{ r.operator }}</strong>：{{ r.content }}</div>
        </el-timeline-item>
      </el-timeline>
      <div v-if="!replies.length" class="hint mb-3">还没有人回过这条工单。</div>

      <div v-if="hasPerm('recon:resolve')" class="reply-box">
        <el-input v-model="draft" type="textarea" :rows="3" placeholder="写清处理结论：谁的问题、补单还是挂账、后续动作" />
        <el-button type="primary" style="margin-top: 8px" @click="submitReply">回复</el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.reply-box { max-width: 720px; }
</style>