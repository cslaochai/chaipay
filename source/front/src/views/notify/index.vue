<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import notifyApi from '@/api/notify'
import DetailDialog from '@/components/DetailDialog.vue'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { statusText, statusType, time, notifyEventText } from '@/lib/format'

const tab = ref('tasks')
const loading = ref(false)
const payDialog = reactive({ open: false, intentNo: '' })
/** 三张表各自服务端分页：tab 上的数字取真实总数，不再取当前页条数 */
const taskRows = ref([])
const eventRows = ref([])
const idemRows = ref([])
const taskPage = ref(1)
const taskSize = ref(20)
const taskTotal = ref(0)
const eventPage = ref(1)
const eventSize = ref(20)
const eventTotal = ref(0)
const idemPage = ref(1)
const idemSize = ref(20)
const idemTotal = ref(0)

const taskFilter = reactive({ state: '' })
const eventFilter = reactive({ status: '' })
const idemFilter = reactive({ merchantNo: '' })

const detail = reactive({ open: false, title: '详情', subject: '', subtitle: '', status: null, fields: [] })

function showTask(row) {
  detail.title = '通知任务详情'
  detail.subject = row.tradeNo
  detail.subtitle = `任务 #${row.id}`
  detail.status = { text: statusText(row.state), type: statusType(row.state) }
  detail.fields = [
    { label: '任务ID', value: row.id, mono: true },
    { label: '网关交易号', value: row.tradeNo, mono: true },
    { label: '状态', value: statusText(row.state) },
    { label: '已尝试', value: `${row.attempt} 次` },
    { label: '下次重试', value: time(row.nextRetryAt) },
    { label: '最后响应', value: row.lastResponse },
    { label: '创建时间', value: time(row.createdAt) }
  ]
  detail.open = true
}

function showEvent(row) {
  detail.title = '事件投递详情'
  detail.subject = row.eventId
  detail.subtitle = notifyEventText(row.eventType)
  detail.status = { text: statusText(row.status), type: statusType(row.status) }
  detail.fields = [
    { label: '事件ID', value: row.eventId, mono: true },
    { label: '事件类型', value: notifyEventText(row.eventType) },
    { label: '关联单号', value: row.refNo, mono: true },
    { label: '状态', value: statusText(row.status) },
    { label: '重试次数', value: row.retryCount },
    { label: '投递时间', value: time(row.sentAt) },
    { label: '创建时间', value: time(row.createdAt) }
  ]
  detail.open = true
}

function showIdem(row) {
  detail.title = '幂等记录详情'
  detail.subject = row.idemKey
  detail.subtitle = row.merchantNo
  detail.status = { text: statusText(row.status), type: statusType(row.status) }
  detail.fields = [
    { label: '商户号', value: row.merchantNo },
    { label: '幂等键', value: row.idemKey, mono: true },
    { label: '状态', value: statusText(row.status) },
    { label: '请求指纹', value: row.requestHash, mono: true },
    { label: '业务单号', value: row.responseRef },
    { label: '创建时间', value: time(row.createdAt) },
    { label: '有效期至', value: time(row.expiresAt) }
  ]
  detail.open = true
}

async function loadTasks() {
  loading.value = true
  try {
    const params = { pageNum: taskPage.value, pageSize: taskSize.value }
    if (taskFilter.state) params.state = taskFilter.state
    const res = await notifyApi.taskPage(params)
    taskRows.value = res.list || []
    taskTotal.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

async function loadEvents() {
  loading.value = true
  try {
    const params = { pageNum: eventPage.value, pageSize: eventSize.value }
    if (eventFilter.status) params.status = eventFilter.status
    const res = await notifyApi.outboxPage(params)
    eventRows.value = res.list || []
    eventTotal.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

async function loadIdem() {
  loading.value = true
  try {
    const params = { pageNum: idemPage.value, pageSize: idemSize.value }
    if (idemFilter.merchantNo) params.merchantNo = idemFilter.merchantNo.trim()
    const res = await notifyApi.idemPage(params)
    idemRows.value = res.list || []
    idemTotal.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

/** 查询：条件变了回第一页 */
function searchTasks() {
  taskPage.value = 1
  loadTasks()
}

function searchEvents() {
  eventPage.value = 1
  loadEvents()
}

function searchIdem() {
  idemPage.value = 1
  loadIdem()
}

function changeTaskPage(p) {
  taskPage.value = p
  loadTasks()
}

function changeTaskSize(s) {
  taskSize.value = s
  taskPage.value = 1
  loadTasks()
}

function changeEventPage(p) {
  eventPage.value = p
  loadEvents()
}

function changeEventSize(s) {
  eventSize.value = s
  eventPage.value = 1
  loadEvents()
}

function changeIdemPage(p) {
  idemPage.value = p
  loadIdem()
}

function changeIdemSize(s) {
  idemSize.value = s
  idemPage.value = 1
  loadIdem()
}

function resetFilter() {
  if (tab.value === 'tasks') {
    taskFilter.state = ''
    searchTasks()
  } else if (tab.value === 'outbox') {
    eventFilter.status = ''
    searchEvents()
  } else {
    idemFilter.merchantNo = ''
    searchIdem()
  }
}

async function load() {
  if (tab.value === 'tasks') await loadTasks()
  else if (tab.value === 'outbox') await loadEvents()
  else await loadIdem()
}

async function retryTask(row) {
  await notifyApi.retryTask(row.id)
  ElMessage.success(`已重新入队：${row.tradeNo}`)
  await loadTasks()
}

async function retryEvent(row) {
  await notifyApi.retryOutbox(row.eventId)
  ElMessage.success(`事件已置为待投递：${row.eventId}`)
  await loadEvents()
}

function goPayment(refNo) {
  if (!refNo || !String(refNo).startsWith('PAY')) return
  payDialog.intentNo = String(refNo)
  payDialog.open = true
}

function onTabChange() {
  load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>通知与接口日志</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item v-if="tab === 'tasks'" label="状态">
            <el-select v-model="taskFilter.state" clearable placeholder="全部状态" style="width: 160px" @change="searchTasks">
              <el-option label="待投递" value="PENDING" />
              <el-option label="已成功" value="SUCCESS" />
              <el-option label="已失败" value="FAILED" />
            </el-select>
          </el-form-item>
          <el-form-item v-else-if="tab === 'outbox'" label="状态">
            <el-select v-model="eventFilter.status" clearable placeholder="全部状态" style="width: 160px" @change="searchEvents">
              <el-option label="待投递" value="PENDING" />
              <el-option label="已投递" value="SENT" />
            </el-select>
          </el-form-item>
          <el-form-item v-else label="商户号">
            <el-input v-model="idemFilter.merchantNo" clearable style="width: 220px" @keyup.enter="searchIdem" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="load">查询</el-button>
            <el-button @click="resetFilter">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card tabs-card" shadow="never">
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <el-tab-pane :label="`通知任务（${taskTotal}）`" name="tasks">
          <el-table v-loading="loading" :data="taskRows" size="small" stripe>
            <el-table-column prop="id" label="任务ID" width="90" />
            <el-table-column class-name="font-mono no-cell" prop="tradeNo" label="网关交易号" min-width="220" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.state)">{{ statusText(row.state) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column align="center" prop="attempt" label="已尝试" width="80" />
            <el-table-column label="下次重试" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.nextRetryAt) }}</span></template>
            </el-table-column>
            <el-table-column prop="lastResponse" label="最后一次响应" min-width="180" show-overflow-tooltip />
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="120">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showTask(row)">详情</el-button>
                <el-button v-perm="'notify:retry'" link type="primary" size="small" @click="retryTask(row)">重发</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="taskPage"
              :page-size="taskSize"
              :total="taskTotal"
              @current-change="changeTaskPage"
              @size-change="changeTaskSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`事件投递（${eventTotal}）`" name="outbox">
          <el-table v-loading="loading" :data="eventRows" size="small" stripe>
            <el-table-column class-name="font-mono no-cell" prop="eventId" label="事件ID" min-width="220" />
            <el-table-column label="事件类型" width="180">
              <template #default="{ row }">{{ notifyEventText(row.eventType) }}</template>
            </el-table-column>
            <el-table-column label="关联单号" min-width="190">
              <template #default="{ row }">
                <el-button v-if="String(row.refNo).startsWith('PAY')" link type="primary" @click="goPayment(row.refNo)">
                  {{ row.refNo }}
                </el-button>
                <span v-else>{{ row.refNo }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column align="center" prop="retryCount" label="重试" width="70" />
            <el-table-column label="投递时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.sentAt) }}</span></template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="120">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showEvent(row)">详情</el-button>
                <el-button v-perm="'notify:retry'" link type="primary" size="small" @click="retryEvent(row)">重发</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="eventPage"
              :page-size="eventSize"
              :total="eventTotal"
              @current-change="changeEventPage"
              @size-change="changeEventSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`幂等记录（${idemTotal}）`" name="idem">
          <el-table v-loading="loading" :data="idemRows" size="small" stripe>
            <el-table-column prop="merchantNo" label="商户号" width="150" />
            <el-table-column class-name="font-mono no-cell" prop="idemKey" label="幂等键" min-width="230" />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="requestHash" label="请求指纹" min-width="170" show-overflow-tooltip />
            <el-table-column label="业务单号" min-width="190">
              <template #default="{ row }">
                <el-button v-if="row.responseRef" link type="primary" @click="goPayment(row.responseRef)">
                  {{ row.responseRef }}
                </el-button>
                <span v-else class="muted">处理中</span>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column label="有效期至" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.expiresAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showIdem(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="idemPage"
              :page-size="idemSize"
              :total="idemTotal"
              @current-change="changeIdemPage"
              @size-change="changeIdemSize"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <DetailDialog
      v-model="detail.open"
      :title="detail.title"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="620px"
    />

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" />
  </div>
</template>
