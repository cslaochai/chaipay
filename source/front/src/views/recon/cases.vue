<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import reconApi from '@/api/recon'
import ops from '@/api/reconOps'
import { hasPerm } from '@/lib/auth'
import { money, time, statusType, statusText, channelName } from '@/lib/format'

const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const keyword = ref('')
const loading = ref(false)
const active = ref(null)
const replies = ref([])
const draft = ref('')

async function load() {
  loading.value = true
  try {
    const res = await reconApi.exceptionPage({
      pageNum: page.value,
      pageSize: size.value,
      keyword: keyword.value.trim() || undefined
    })
    rows.value = res.list || []
    total.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  keyword.value = ''
  page.value = 1
  load()
}

function changePage(p) {
  page.value = p
  load()
}

function changeSize(s) {
  size.value = s
  page.value = 1
  load()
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
    </div>

    <el-card shadow="never" class="mb-3">
      <div class="card-head">
        <span class="hint">未处理的差错共 {{ total }} 笔</span>
      </div>
      <el-form :inline="true" class="mb-3" @submit.prevent>
        <el-form-item label="通道流水号">
          <el-input v-model="keyword" clearable placeholder="通道流水号" style="width: 220px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="search">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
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
      <div class="list-footer">
        <ListPager
          :current-page="page"
          :page-size="size"
          :total="total"
          @current-change="changePage"
          @size-change="changeSize"
        />
      </div>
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