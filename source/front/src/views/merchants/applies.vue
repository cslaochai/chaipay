<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import merchantApplyApi from '@/api/merchantApply'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import {
  applyStatusText, applyStatusType, applyTypeText, auditResultText, countryText, mccText,
  subjectTypeText, time
} from '@/lib/format'

const STATUSES = [
  { value: 'SUBMITTED', label: '待审核' },
  { value: 'SUPPLEMENT', label: '待补件' },
  { value: 'CHANNEL_PENDING', label: '通道审核中' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' }
]
const APPLY_TYPES = [
  { value: 'NEW', label: '新进件' },
  { value: 'UPGRADE', label: '升级' },
  { value: 'CHANGE', label: '变更' },
  { value: 'RE_KYC', label: '复审' }
]
const SUBJECTS = [
  { value: 'ENTERPRISE', label: '企业' },
  { value: 'INDIVIDUAL', label: '个体工商户' },
  { value: 'PERSON', label: '个人' }
]
const COUNTRIES = ['CN', 'US', 'SG', 'GB', 'HK', 'JP', 'AU', 'DE']
const CURRENCIES = ['USD', 'CNY', 'EUR', 'GBP', 'SGD', 'HKD', 'JPY']
const RISK_LEVELS = [
  { value: 'LOW', label: '低风险' },
  { value: 'NORMAL', label: '普通' },
  { value: 'HIGH', label: '高风险' }
]

const loading = ref(false)
const list = ref([])
const filter = reactive({ status: '', keyword: '' })
const { page, size, total, rows } = usePager(list)

async function load() {
  loading.value = true
  try {
    list.value = await merchantApplyApi.list({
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

/* ---------------- 新建 / 补件 ---------------- */

const formOpen = ref(false)
const saving = ref(false)
const editing = ref('')
const form = reactive({
  applyType: 'NEW',
  subjectType: 'ENTERPRISE',
  companyName: '',
  licenseNo: '',
  legalName: '',
  legalIdNo: '',
  businessScope: '',
  contactName: '',
  contactMobile: '',
  contactEmail: '',
  countryCode: 'CN',
  mcc: '5411',
  channelCode: ''
})

function resetForm() {
  Object.assign(form, {
    applyType: 'NEW', subjectType: 'ENTERPRISE', companyName: '', licenseNo: '', legalName: '',
    legalIdNo: '', businessScope: '', contactName: '', contactMobile: '', contactEmail: '',
    countryCode: 'CN', mcc: '5411', channelCode: ''
  })
}

function openCreate() {
  editing.value = ''
  resetForm()
  formOpen.value = true
}

function openSupplement(row) {
  editing.value = row.applyNo
  Object.assign(form, {
    applyType: row.applyType,
    subjectType: row.subjectType,
    companyName: row.companyName || '',
    licenseNo: row.licenseNo || '',
    legalName: row.legalName || '',
    legalIdNo: row.legalIdNo || '',
    businessScope: row.businessScope || '',
    contactName: row.contactName || '',
    contactMobile: row.contactMobile || '',
    contactEmail: row.contactEmail || '',
    countryCode: row.countryCode || 'CN',
    mcc: row.mcc || '',
    channelCode: row.channelCode || ''
  })
  formOpen.value = true
}

async function submitForm() {
  if (!form.companyName.trim()) return ElMessage.warning('请填写企业名称')
  if (!form.contactName.trim()) return ElMessage.warning('请填写联系人')
  if (!form.contactMobile.trim()) return ElMessage.warning('请填写联系电话')
  saving.value = true
  try {
    const payload = { ...form, channelCode: form.channelCode || undefined }
    if (editing.value) {
      await merchantApplyApi.supplement(editing.value, payload)
      ElMessage.success('已补件并重新提交审核')
    } else {
      await merchantApplyApi.submit(payload)
      ElMessage.success('进件已提交，等待审核')
    }
    formOpen.value = false
    await load()
  } finally {
    saving.value = false
  }
}

/* ---------------- 审核 ---------------- */

const reviewOpen = ref(false)
const reviewing = ref(false)
const current = ref(null)
const review = reactive({
  result: 'PASS',
  remark: '',
  settlementCurrency: 'USD',
  feeRateBps: 60,
  fixedFeeMinor: 0,
  riskLevel: 'NORMAL'
})

function openReview(row) {
  current.value = row
  review.result = 'PASS'
  review.remark = ''
  review.settlementCurrency = 'USD'
  review.feeRateBps = 60
  review.fixedFeeMinor = 0
  review.riskLevel = 'NORMAL'
  reviewOpen.value = true
}

async function submitReview() {
  if (review.result !== 'PASS' && !review.remark.trim()) {
    return ElMessage.warning('驳回或退回补件必须填写意见')
  }
  reviewing.value = true
  try {
    await merchantApplyApi.review(current.value.applyNo, {
      result: review.result,
      remark: review.remark.trim() || undefined,
      settlementCurrency: review.result === 'PASS' ? review.settlementCurrency : undefined,
      feeRateBps: review.result === 'PASS' ? review.feeRateBps : undefined,
      fixedFeeMinor: review.result === 'PASS' ? Math.round(review.fixedFeeMinor * 100) : undefined,
      riskLevel: review.result === 'PASS' ? review.riskLevel : undefined
    })
    ElMessage.success(review.result === 'PASS' ? '已通过，商户号已生成' : '审核结论已记录')
    reviewOpen.value = false
    await load()
  } finally {
    reviewing.value = false
  }
}

/* ---------------- 详情 ---------------- */

const detailOpen = ref(false)
const detail = ref(null)

async function openDetail(row) {
  detail.value = await merchantApplyApi.detail(row.applyNo)
  detailOpen.value = true
}

function maskId(value) {
  if (!value) return '—'
  const s = String(value)
  return s.length <= 8 ? s : `${s.slice(0, 4)}****${s.slice(-4)}`
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>进件管理</h2>
        <p class="sub">资料先落在申请单，审核通过才生成商户号——商户进来之后，才有交易、结算和对账。</p>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button v-perm="'merchant:create'" type="primary" @click="openCreate">新建进件</el-button>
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
            <el-input v-model="filter.keyword" clearable placeholder="企业名 / 执照号 / 申请号" style="width: 240px"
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
        <h3>申请单</h3>
        <span class="hint">共 {{ total }} 张，待审核与待补件的单子需要人工处理</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="申请号" width="180">
          <template #default="{ row }"><span class="font-mono">{{ row.applyNo }}</span></template>
        </el-table-column>
        <el-table-column prop="companyName" label="企业名称" min-width="200" show-overflow-tooltip />
        <el-table-column label="主体" width="110">
          <template #default="{ row }"><span class="muted">{{ subjectTypeText(row.subjectType) }}</span></template>
        </el-table-column>
        <el-table-column label="国家" width="110">
          <template #default="{ row }">{{ countryText(row.countryCode) }}</template>
        </el-table-column>
        <el-table-column label="行业" width="130">
          <template #default="{ row }"><span class="muted">{{ mccText(row.mcc) }}</span></template>
        </el-table-column>
        <el-table-column prop="contactName" label="联系人" width="100" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="applyStatusType(row.status)">{{ applyStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.submittedAt || row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="170">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button v-if="['SUBMITTED', 'REVIEWING', 'SUPPLEMENT', 'CHANNEL_PENDING'].includes(row.status)"
                       v-perm="'merchant:review'" link type="primary" size="small" @click="openReview(row)">审核</el-button>
            <el-button v-if="['SUPPLEMENT', 'REJECTED'].includes(row.status)"
                       v-perm="'merchant:edit'" link type="warning" size="small" @click="openSupplement(row)">补件</el-button>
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
      审核通过时会用申请单里的企业名称、注册国、行业码生成商户号（如 MERUS0001），同时把结算币种、费率与风险等级定下来；
      驳回与退回补件必须写意见，全部落在审核轨迹里，补件后再审会新增一条记录而不是覆盖。
    </p>

    <el-dialog v-model="formOpen" :title="editing ? '补件' : '新建进件'" width="720px">
      <el-form label-width="104px">
        <el-form-item label="申请类型">
          <el-select v-model="form.applyType" style="width: 160px">
            <el-option v-for="t in APPLY_TYPES" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
          <span class="muted" style="margin-left: 12px">主体</span>
          <el-select v-model="form.subjectType" style="width: 150px; margin-left: 8px">
            <el-option v-for="s in SUBJECTS" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="企业名称">
          <el-input v-model="form.companyName" maxlength="120" placeholder="与营业执照一致" />
        </el-form-item>
        <el-form-item label="执照号">
          <el-input v-model="form.licenseNo" maxlength="40" placeholder="统一社会信用代码 / 商业登记号" />
        </el-form-item>
        <el-form-item label="法人">
          <el-input v-model="form.legalName" maxlength="60" style="width: 180px" />
          <el-input v-model="form.legalIdNo" maxlength="64" placeholder="法人证件号" style="width: 260px; margin-left: 10px" />
        </el-form-item>
        <el-form-item label="注册地与行业">
          <el-select v-model="form.countryCode" style="width: 140px">
            <el-option v-for="c in COUNTRIES" :key="c" :label="countryText(c)" :value="c" />
          </el-select>
          <el-input v-model="form.mcc" maxlength="8" placeholder="MCC 如 5411" style="width: 160px; margin-left: 10px" />
        </el-form-item>
        <el-form-item label="经营范围">
          <el-input v-model="form.businessScope" type="textarea" :rows="2" maxlength="500"
                    placeholder="跨境贸易、货物出口等，外汇真实性审核会看" />
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="form.contactName" maxlength="40" style="width: 160px" />
          <el-input v-model="form.contactMobile" maxlength="32" placeholder="联系电话" style="width: 200px; margin-left: 10px" />
        </el-form-item>
        <el-form-item label="联系邮箱">
          <el-input v-model="form.contactEmail" maxlength="80" style="width: 280px" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reviewOpen" title="进件审核" width="620px">
      <el-form label-width="104px">
        <el-form-item label="企业">
          <span>{{ current?.companyName }}</span>
          <span class="muted" style="margin-left: 10px">{{ countryText(current?.countryCode) }} · {{ mccText(current?.mcc) }}</span>
        </el-form-item>
        <el-form-item label="审核结论">
          <el-radio-group v-model="review.result">
            <el-radio value="PASS">通过并开户</el-radio>
            <el-radio value="REJECT">驳回</el-radio>
            <el-radio value="RETURN">退回补件</el-radio>
          </el-radio-group>
        </el-form-item>
        <template v-if="review.result === 'PASS'">
          <el-form-item label="结算币种">
            <el-select v-model="review.settlementCurrency" style="width: 160px">
              <el-option v-for="c in CURRENCIES" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
          <el-form-item label="费率">
            <el-input-number v-model="review.feeRateBps" :min="0" :max="1000" :step="5" style="width: 140px" />
            <span class="muted" style="margin-left: 8px">个基点（60 即 0.60%）</span>
          </el-form-item>
          <el-form-item label="固定手续费">
            <el-input-number v-model="review.fixedFeeMinor" :min="0" :precision="2" :step="0.1" style="width: 140px" />
            <span class="muted" style="margin-left: 8px">元 / 笔</span>
          </el-form-item>
          <el-form-item label="风险等级">
            <el-select v-model="review.riskLevel" style="width: 160px">
              <el-option v-for="r in RISK_LEVELS" :key="r.value" :label="r.label" :value="r.value" />
            </el-select>
          </el-form-item>
        </template>
        <el-form-item label="审核意见">
          <el-input v-model="review.remark" type="textarea" :rows="3" maxlength="300"
                    placeholder="驳回与退回补件必填，通过可不填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewOpen = false">取消</el-button>
        <el-button type="primary" :loading="reviewing" @click="submitReview">提交审核</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailOpen" title="进件详情" width="720px">
      <template v-if="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="申请号" :span="2">
            <span class="font-mono">{{ detail.apply.applyNo }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="企业名称">{{ detail.apply.companyName }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag size="small" :type="applyStatusType(detail.apply.status)">
              {{ applyStatusText(detail.apply.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="申请类型">{{ applyTypeText(detail.apply.applyType) }}</el-descriptions-item>
          <el-descriptions-item label="主体类型">{{ subjectTypeText(detail.apply.subjectType) }}</el-descriptions-item>
          <el-descriptions-item label="执照号">{{ detail.apply.licenseNo || '—' }}</el-descriptions-item>
          <el-descriptions-item label="法人">
            {{ detail.apply.legalName || '—' }}（{{ maskId(detail.apply.legalIdNo) }}）
          </el-descriptions-item>
          <el-descriptions-item label="注册地">{{ countryText(detail.apply.countryCode) }}</el-descriptions-item>
          <el-descriptions-item label="行业">{{ mccText(detail.apply.mcc) }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ detail.apply.contactName }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ detail.apply.contactMobile }}</el-descriptions-item>
          <el-descriptions-item label="经营范围" :span="2">{{ detail.apply.businessScope || '—' }}</el-descriptions-item>
          <el-descriptions-item label="商户号" :span="2">
            <span class="font-mono">{{ detail.apply.merchantNo || '未生成' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="审核人">{{ detail.apply.reviewer || '—' }}</el-descriptions-item>
          <el-descriptions-item label="补件说明">{{ detail.apply.rejectReason || '—' }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="timeline-title">审核轨迹</h4>
        <el-timeline v-if="detail.audits && detail.audits.length">
          <el-timeline-item v-for="a in detail.audits" :key="a.id" :timestamp="time(a.auditedAt)"
                            :type="a.result === 'PASS' ? 'success' : a.result === 'REJECT' ? 'danger' : 'warning'">
            <div>{{ a.auditor }} · {{ auditResultText(a.result) }}</div>
            <div class="muted">{{ a.remark || '—' }}</div>
          </el-timeline-item>
        </el-timeline>
        <p v-else class="muted">还没有审核记录</p>
      </template>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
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
</style>
