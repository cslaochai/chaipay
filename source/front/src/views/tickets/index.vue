<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import ticketApi from '@/api/ticket'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import {
  ticketCategoryText, ticketPriorityText, ticketPriorityType, ticketStatusText, ticketStatusType, time
} from '@/lib/format'

const STATUSES = [
  { value: 'OPEN', label: '待受理' },
  { value: 'PROCESSING', label: '处理中' },
  { value: 'RESOLVED', label: '已解决' },
  { value: 'CLOSED', label: '已归档' }
]
const CATEGORIES = [
  { value: 'SETTLE', label: '结算' },
  { value: 'TRADE', label: '交易' },
  { value: 'TECH', label: '技术' },
  { value: 'COMPLIANCE', label: '合规' }
]
const PRIORITIES = [
  { value: 'P1', label: '紧急' },
  { value: 'P2', label: '较高' },
  { value: 'P3', label: '一般' }
]

const loading = ref(false)
const list = ref([])
const filter = reactive({ status: '', keyword: '' })
const { page, size, total, rows } = usePager(list)

async function load() {
  loading.value = true
  try {
    list.value = await ticketApi.list({
      status: filter.status || undefined,
      keyword: filter.keyword.trim() || undefined
    })
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filter.status = ''
  filter.keyword = ''
  search()
}

/* ---------------- 新建 ---------------- */

const createOpen = ref(false)
const creating = ref(false)
const form = reactive({ merchantNo: '', category: 'SETTLE', title: '', priority: 'P2', content: '' })

function openCreate() {
  Object.assign(form, { merchantNo: '', category: 'SETTLE', title: '', priority: 'P2', content: '' })
  createOpen.value = true
}

async function submitCreate() {
  if (!form.title.trim()) return ElMessage.warning('请填写工单标题')
  creating.value = true
  try {
    await ticketApi.create({
      merchantNo: form.merchantNo.trim() || undefined,
      category: form.category,
      title: form.title.trim(),
      priority: form.priority,
      content: form.content.trim() || undefined
    })
    ElMessage.success('工单已创建')
    createOpen.value = false
    await load()
  } finally {
    creating.value = false
  }
}

/* ---------------- 详情与流转 ---------------- */

const detailOpen = ref(false)
const detail = ref(null)
const busy = ref(false)
const replyText = ref('')

async function openDetail(row) {
  detail.value = await ticketApi.detail(row.ticketNo)
  replyText.value = ''
  detailOpen.value = true
}

async function refreshDetail() {
  if (!detail.value) return
  detail.value = await ticketApi.detail(detail.value.ticket.ticketNo)
  await load()
}

async function acceptTicket() {
  busy.value = true
  try {
    await ticketApi.accept(detail.value.ticket.ticketNo)
    ElMessage.success('已受理')
    await refreshDetail()
  } finally {
    busy.value = false
  }
}

async function sendReply() {
  if (!replyText.value.trim()) return ElMessage.warning('请填写回复内容')
  busy.value = true
  try {
    await ticketApi.reply(detail.value.ticket.ticketNo, replyText.value.trim())
    replyText.value = ''
    await refreshDetail()
  } finally {
    busy.value = false
  }
}

async function resolveTicket() {
  busy.value = true
  try {
    await ticketApi.resolve(detail.value.ticket.ticketNo, replyText.value.trim() || undefined)
    replyText.value = ''
    ElMessage.success('工单已解决')
    await refreshDetail()
  } finally {
    busy.value = false
  }
}

async function closeTicket() {
  busy.value = true
  try {
    await ticketApi.close(detail.value.ticket.ticketNo)
    ElMessage.success('工单已归档')
    await refreshDetail()
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>客服工单</h2>
        <p class="sub">商户报结算差错、交易异常、合规问询都从这里进；受理、回复、结单、归档全程留痕。</p>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button v-perm="'ticket:handle'" type="primary" @click="openCreate">新建工单</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 150px" @change="search">
              <el-option v-for="s in STATUSES" :key="s.value" :label="s.label" :value="s.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="关键字">
            <el-input v-model="filter.keyword" clearable placeholder="工单号 / 标题 / 商户号" style="width: 240px"
                      @keyup.enter="search" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>工单列表</h3>
        <span class="hint">共 {{ total }} 条，P1 需当日响应</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="工单号" width="180">
          <template #default="{ row }"><span class="font-mono">{{ row.ticketNo }}</span></template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
        <el-table-column label="商户号" width="130">
          <template #default="{ row }"><span class="font-mono muted">{{ row.merchantNo || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="分类" width="90">
          <template #default="{ row }">{{ ticketCategoryText(row.category) }}</template>
        </el-table-column>
        <el-table-column label="优先级" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="ticketPriorityType(row.priority)">{{ ticketPriorityText(row.priority) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="ticketStatusType(row.status)">{{ ticketStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处理人" width="110">
          <template #default="{ row }"><span class="font-mono">{{ row.assignee || '未分配' }}</span></template>
        </el-table-column>
        <el-table-column label="最近更新" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.updatedAt || row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button v-perm="'ticket:handle'" link type="primary" size="small" @click="openDetail(row)">处理</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :page-sizes="PAGE_SIZES"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
        />
      </div>
    </el-card>

    <p class="hint">
      工单状态：待受理 → 处理中 → 已解决 → 已归档。首次回复会自动受理并记下处理人；
      结单时必须留下结论，归档后不再接受回复，但整条对话仍可回查。
    </p>

    <el-dialog v-model="createOpen" title="新建工单" width="620px">
      <el-form label-width="92px">
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="120" placeholder="如：12 月 10 日结算金额与我方账单差 320.5 美元" />
        </el-form-item>
        <el-form-item label="商户号">
          <el-input v-model="form.merchantNo" maxlength="40" placeholder="可留空（平台内部事务）" style="width: 240px" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.category" style="width: 160px">
            <el-option v-for="c in CATEGORIES" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
          <span class="muted" style="margin-left: 12px">优先级</span>
          <el-select v-model="form.priority" style="width: 120px; margin-left: 8px">
            <el-option v-for="p in PRIORITIES" :key="p.value" :label="p.label" :value="p.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="问题描述">
          <el-input v-model="form.content" type="textarea" :rows="4" maxlength="1000"
                    placeholder="什么时候、哪笔单、差多少、期望怎么处理" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailOpen" title="工单处理" width="760px">
      <template v-if="detail">
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item label="工单号">
            <span class="font-mono">{{ detail.ticket.ticketNo }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag size="small" :type="ticketStatusType(detail.ticket.status)">
              {{ ticketStatusText(detail.ticket.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="优先级">
            <el-tag size="small" :type="ticketPriorityType(detail.ticket.priority)">
              {{ ticketPriorityText(detail.ticket.priority) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="商户号">{{ detail.ticket.merchantNo || '—' }}</el-descriptions-item>
          <el-descriptions-item label="分类">{{ ticketCategoryText(detail.ticket.category) }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{ detail.ticket.assignee || '未分配' }}</el-descriptions-item>
          <el-descriptions-item label="标题" :span="3">{{ detail.ticket.title }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="timeline-title">处理记录</h4>
        <el-timeline>
          <el-timeline-item v-for="m in detail.messages" :key="m.id" :timestamp="time(m.sentAt)">
            <div class="msg-head">
              <span class="font-mono">{{ m.sender }}</span>
            </div>
            <div class="msg-body">{{ m.content }}</div>
          </el-timeline-item>
        </el-timeline>

        <div v-if="detail.ticket.status !== 'CLOSED'" class="reply-box">
          <el-input v-model="replyText" type="textarea" :rows="3" maxlength="1000"
                    placeholder="写回复或结论，结单时这段会作为结单说明" />
        </div>
      </template>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
        <template v-if="detail">
          <el-button v-if="detail.ticket.status === 'OPEN'" v-perm="'ticket:handle'" :loading="busy" @click="acceptTicket">受理</el-button>
          <el-button v-if="detail.ticket.status !== 'CLOSED'" v-perm="'ticket:handle'" :loading="busy" @click="sendReply">回复</el-button>
          <el-button v-if="['OPEN', 'PROCESSING'].includes(detail.ticket.status)" v-perm="'ticket:handle'" type="primary" :loading="busy"
                     @click="resolveTicket">结单</el-button>
          <el-button v-if="detail.ticket.status !== 'CLOSED'" v-perm="'ticket:close'" type="danger" plain :loading="busy"
                     @click="closeTicket">归档</el-button>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.timeline-title {
  margin: 20px 0 12px;
  font-size: 14px;
  font-weight: 600;
}
.msg-head {
  font-size: 12px;
  color: var(--text-muted, #909399);
  margin-bottom: 4px;
}
.msg-body {
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}
.reply-box {
  margin-top: 12px;
}
</style>
