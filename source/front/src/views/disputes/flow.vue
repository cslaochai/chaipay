<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import disputeApi from '@/api/dispute'
import flowApi from '@/api/disputeFlow'
import { hasPerm } from '@/lib/auth'
import { money, time, statusType, statusText, intentTail } from '@/lib/format'

const disputes = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const current = ref('')
const detailRow = ref(null)
const stages = ref([])
const reps = ref([])
const arbs = ref([])

const STAGE_NAME = {
  RETRIEVAL: '调单（Retrieval）',
  CHARGEBACK: '正式拒付（Chargeback）',
  REPRESENTMENT: '举证（Representment）',
  ARBITRATION: '仲裁（Arbitration）',
  CLOSED: '结案'
}

const detail = computed(() => detailRow.value)

async function loadList() {
  const res = await disputeApi.page({ pageNum: page.value, pageSize: size.value })
  disputes.value = res.list || []
  total.value = Number(res.total || 0)
  if (!current.value && disputes.value.length) {
    await select(disputes.value[0].disputeNo)
  }
}

function changePage(p) {
  page.value = p
  loadList()
}

function changeSize(s) {
  size.value = s
  page.value = 1
  loadList()
}

async function select(disputeNo) {
  current.value = disputeNo
  detailRow.value = disputes.value.find(d => d.disputeNo === disputeNo) || detailRow.value
  await refresh()
}

async function refresh() {
  if (!current.value) return
  stages.value = await flowApi.stages(current.value)
  reps.value = await flowApi.representments(current.value)
  arbs.value = await flowApi.arbitrations(current.value)
}

async function open() {
  await flowApi.open(current.value, '运营受理，进入调单')
  ElMessage.success('已开案')
  await refresh()
}

async function chargeback() {
  await flowApi.chargeback(current.value, '调单完成，转入正式拒付')
  ElMessage.success('已转入正式拒付')
  await refresh()
}

async function represent() {
  const { value } = await ElMessageBox.prompt('填写举证摘要（物流签收、IP 设备、AVS/CVV 结果等）', '提交举证', {
    inputType: 'textarea', inputPlaceholder: '例：DHL 签收单号 xxx，签收人 Zhang，IP 与账单地址一致'
  })
  if (!value) return
  await flowApi.represent(current.value, value)
  ElMessage.success('举证已提交，等待发卡行复核')
  await refresh()
}

async function arbitrate() {
  const { value } = await ElMessageBox.prompt('卡组织（VISA / MASTERCARD）', '申请仲裁', { inputValue: 'VISA' })
  await flowApi.arbitrate(current.value, value || 'VISA')
  ElMessage.success('仲裁已提交')
  await refresh()
}

async function decide(arb) {
  const { value } = await ElMessageBox.prompt('裁决结果：WON / LOST / SPLIT', '记录裁决', { inputValue: 'WON' })
  if (!value) return
  await flowApi.decide(arb.arbitrationNo, value.toUpperCase())
  ElMessage.success('裁决已记录')
  await loadList()
}

async function expireOverdue() {
  const res = await flowApi.expireOverdue()
  ElMessage.success(`已关闭 ${res.expired} 条逾期阶段`)
  await refresh()
}

onMounted(loadList)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h2>拒付流程</h2></div>
      <div class="toolbar">
        <el-button v-if="hasPerm('dispute:handle')" @click="expireOverdue">清理逾期阶段</el-button>
      </div>
    </div>

    <el-card shadow="never" class="mb-3">
      <div class="card-head">
              </div>
      <el-table :data="disputes" size="small" stripe highlight-current-row @row-click="r => select(r.disputeNo)">
        <el-table-column label="案件号" min-width="180">
          <template #default="{ row }">{{ intentTail(row.disputeNo) }}</template>
        </el-table-column>
        <el-table-column prop="merchantNo" label="商户号" min-width="140" />
        <el-table-column label="金额" width="130">
          <template #default="{ row }">{{ money(row.amountMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column prop="reasonCode" label="原因码" width="100" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="开案时间" width="170">
          <template #default="{ row }">{{ time(row.openedAt) }}</template>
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

    <el-card v-if="detail" shadow="never">
      <div class="card-head">
        <h3>{{ detail.disputeNo }}</h3>
        <div>
          <el-button v-if="hasPerm('dispute:handle')" size="small" @click="open">开案 / 调单</el-button>
          <el-button v-if="hasPerm('dispute:handle')" size="small" @click="chargeback">转正式拒付</el-button>
          <el-button v-if="hasPerm('dispute:handle')" size="small" type="primary" @click="represent">提交举证</el-button>
          <el-button v-if="hasPerm('dispute:arbitrate')" size="small" type="warning" @click="arbitrate">申请仲裁</el-button>
        </div>
      </div>

      <el-timeline>
        <el-timeline-item
          v-for="s in stages" :key="s.lifecycleNo"
          :timestamp="'截止 ' + time(s.deadline)"
          :type="s.completedAt ? 'success' : 'primary'">
          <div>
            <strong>{{ STAGE_NAME[s.stage] || s.stage }}</strong>
            <span v-if="s.completedAt" class="hint"> · 完成于 {{ time(s.completedAt) }}</span>
            <div class="hint">{{ s.note }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>
      <div v-if="!stages.length" class="hint mb-3">还没有流程记录，点「开案 / 调单」开始。</div>

      <el-row :gutter="16">
        <el-col :span="12">
          <h4>举证记录</h4>
          <el-table :data="reps" size="small" border>
            <el-table-column prop="representNo" label="单号" min-width="150" />
            <el-table-column label="金额" width="110">
              <template #default="{ row }">{{ money(row.amountMinor, detail.currency) }}</template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column label="提交" width="160">
              <template #default="{ row }">{{ time(row.submittedAt) }}</template>
            </el-table-column>
          </el-table>
        </el-col>
        <el-col :span="12">
          <h4>仲裁记录</h4>
          <el-table :data="arbs" size="small" border>
            <el-table-column prop="arbitrationNo" label="仲裁号" min-width="150" />
            <el-table-column prop="scheme" label="卡组织" width="110" />
            <el-table-column label="结果" width="90">
              <template #default="{ row }">{{ row.result || '待裁决' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button v-if="!row.result && hasPerm('dispute:arbitrate')" link type="primary" @click="decide(row)">记录裁决</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-col>
      </el-row>
    </el-card>
  </div>
</template>