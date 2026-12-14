<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import complianceApi from '@/api/compliance'
import { time } from '@/lib/format'

const tab = ref('kyc')
const loading = ref(false)
const kycs = ref([])
const screenings = ref([])
const kycStatus = ref('')
const screenStatus = ref('')

const kycDialog = reactive({
  open: false,
  submitting: false,
  form: { merchantNo: '', merchantName: '', bizType: 'ECOMMERCE', country: 'CN', docsOk: true, uboCount: 1 }
})

const screenDialog = reactive({
  open: false,
  submitting: false,
  form: { subjectType: 'MERCHANT', subjectRef: '', subjectName: '' }
})

const reviewDialog = reactive({
  open: false,
  submitting: false,
  kyc: null,
  riskLevel: 'MEDIUM',
  remark: ''
})

const RISK_TEXT = { LOW: '低风险', MEDIUM: '中风险', HIGH: '高风险' }
const KYC_STATUS = { PENDING: { text: '待审核', type: 'warning' }, APPROVED: { text: '已通过', type: 'success' }, REJECTED: { text: '已驳回', type: 'danger' } }
const LIST_TEXT = { SANCTION: '制裁名单', PEP: '政要名单', ADVERSE: '负面新闻' }

async function load() {
  loading.value = true
  try {
    kycs.value = (await complianceApi.kyc(kycStatus.value || undefined, 200)) || []
    screenings.value = (await complianceApi.screenings(screenStatus.value || undefined, 200)) || []
  } finally {
    loading.value = false
  }
}

function openKyc() {
  kycDialog.form = { merchantNo: '', merchantName: '', bizType: 'ECOMMERCE', country: 'CN', docsOk: true, uboCount: 1 }
  kycDialog.open = true
}

async function submitKyc() {
  const f = kycDialog.form
  if (!f.merchantNo) {
    ElMessage.warning('请填写商户号')
    return
  }
  kycDialog.submitting = true
  try {
    await complianceApi.submitKyc(f)
    ElMessage.success('已进入审核队列')
    kycDialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '提交失败')
  } finally {
    kycDialog.submitting = false
  }
}

function openReview(row) {
  reviewDialog.kyc = row
  reviewDialog.riskLevel = 'MEDIUM'
  reviewDialog.remark = ''
  reviewDialog.open = true
}

async function approve() {
  reviewDialog.submitting = true
  try {
    await complianceApi.approve(reviewDialog.kyc.kycNo, reviewDialog.riskLevel, reviewDialog.remark)
    ElMessage.success('已通过')
    reviewDialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '审核失败')
  } finally {
    reviewDialog.submitting = false
  }
}

async function reject() {
  if (!reviewDialog.remark) {
    ElMessage.warning('驳回必须写原因')
    return
  }
  reviewDialog.submitting = true
  try {
    await complianceApi.reject(reviewDialog.kyc.kycNo, reviewDialog.remark)
    ElMessage.success('已驳回')
    reviewDialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '审核失败')
  } finally {
    reviewDialog.submitting = false
  }
}

function openScreen() {
  screenDialog.form = { subjectType: 'MERCHANT', subjectRef: '', subjectName: '' }
  screenDialog.open = true
}

async function submitScreen() {
  const f = screenDialog.form
  if (!f.subjectRef) {
    ElMessage.warning('请填写主体编号')
    return
  }
  screenDialog.submitting = true
  try {
    const rows = await complianceApi.screen(f)
    const hits = rows.filter(r => r.status === 'HIT')
    if (hits.length) {
      ElMessage.warning(`命中 ${hits.length} 条名单：${hits.map(h => LIST_TEXT[h.listType]).join('、')}`)
    } else {
      ElMessage.success('三类名单均未命中')
    }
    screenDialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '筛查失败')
  } finally {
    screenDialog.submitting = false
  }
}

function confirmReject(row) {
  ElMessageBox.prompt('请填写驳回原因', '驳回 KYC', { inputPlaceholder: '如 营业执照模糊' })
    .then(async ({ value }) => {
      await complianceApi.reject(row.kycNo, value)
      ElMessage.success('已驳回')
      await load()
    })
    .catch(() => {})
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>合规审核</h2>
        <span class="hint">进件先过 KYC，再跑制裁 / 政要 / 负面新闻三类名单筛查</span>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button @click="openScreen">名单筛查</el-button>
        <el-button type="primary" @click="openKyc">提交 KYC</el-button>
      </div>
    </div>

    <el-card class="table-card" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane label="KYC 审核" name="kyc">
          <div class="card-head">
            <h3>商户 KYC</h3>
            <el-select v-model="kycStatus" clearable placeholder="全部状态" style="width: 140px" @change="load">
              <el-option label="待审核" value="PENDING" />
              <el-option label="已通过" value="APPROVED" />
              <el-option label="已驳回" value="REJECTED" />
            </el-select>
          </div>
          <el-table v-loading="loading" :data="kycs" size="small" stripe>
            <el-table-column class-name="font-mono" prop="kycNo" label="审核单号" min-width="180" />
            <el-table-column prop="merchantNo" label="商户号" width="130" />
            <el-table-column prop="merchantName" label="商户名称" min-width="150" />
            <el-table-column prop="country" label="注册地" width="80" />
            <el-table-column label="材料" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.docsOk === 1 ? 'success' : 'danger'">{{ row.docsOk === 1 ? '齐全' : '缺' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="UBO" width="70" align="right">
              <template #default="{ row }"><span class="num">{{ row.uboCount }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="KYC_STATUS[row.status]?.type || 'info'">{{ KYC_STATUS[row.status]?.text || row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="风险" width="90">
              <template #default="{ row }">{{ row.riskLevel ? (RISK_TEXT[row.riskLevel] || row.riskLevel) : '-' }}</template>
            </el-table-column>
            <el-table-column prop="reviewer" label="审核人" width="100" />
            <el-table-column label="提交时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.submittedAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="130">
              <template #default="{ row }">
                <template v-if="row.status === 'PENDING'">
                  <el-button link type="primary" size="small" @click="openReview(row)">审核</el-button>
                  <el-button link type="danger" size="small" @click="confirmReject(row)">驳回</el-button>
                </template>
                <span v-else class="muted">{{ row.reviewRemark || '已处理' }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="名单筛查" name="screen">
          <div class="card-head">
            <h3>筛查记录</h3>
            <el-select v-model="screenStatus" clearable placeholder="全部结果" style="width: 140px" @change="load">
              <el-option label="命中" value="HIT" />
              <el-option label="通过" value="CLEAR" />
            </el-select>
          </div>
          <el-table v-loading="loading" :data="screenings" size="small" stripe>
            <el-table-column class-name="font-mono" prop="screenNo" label="筛查单号" min-width="180" />
            <el-table-column prop="subjectRef" label="主体编号" width="140" />
            <el-table-column prop="subjectName" label="主体名称" min-width="160" />
            <el-table-column label="名单类型" width="110">
              <template #default="{ row }">{{ LIST_TEXT[row.listType] || row.listType }}</template>
            </el-table-column>
            <el-table-column label="结果" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'HIT' ? 'danger' : 'success'">{{ row.status === 'HIT' ? '命中' : '通过' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="相似度" width="90" align="right">
              <template #default="{ row }"><span class="num">{{ row.matchScore }}</span></template>
            </el-table-column>
            <el-table-column prop="listName" label="命中名单" min-width="150" />
            <el-table-column label="时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="kycDialog.open" title="提交 KYC" width="480px">
      <el-form label-width="96px">
        <el-form-item label="商户号"><el-input v-model="kycDialog.form.merchantNo" placeholder="如 MERCN1740" /></el-form-item>
        <el-form-item label="商户名称"><el-input v-model="kycDialog.form.merchantName" /></el-form-item>
        <el-form-item label="业务类型">
          <el-select v-model="kycDialog.form.bizType" style="width: 180px">
            <el-option label="跨境电商" value="ECOMMERCE" />
            <el-option label="服务贸易" value="SERVICE" />
            <el-option label="货物贸易" value="GOODS" />
          </el-select>
        </el-form-item>
        <el-form-item label="注册地">
          <el-select v-model="kycDialog.form.country" style="width: 180px">
            <el-option label="中国 CN" value="CN" />
            <el-option label="新加坡 SG" value="SG" />
            <el-option label="香港 HK" value="HK" />
          </el-select>
        </el-form-item>
        <el-form-item label="材料齐全"><el-switch v-model="kycDialog.form.docsOk" /></el-form-item>
        <el-form-item label="受益所有人">
          <el-input-number v-model="kycDialog.form.uboCount" :min="0" :max="20" style="width: 120px" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="kycDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="kycDialog.submitting" @click="submitKyc">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reviewDialog.open" title="审核 KYC" width="480px">
      <el-descriptions :column="2" border size="small" style="margin-bottom: 16px">
        <el-descriptions-item label="商户">{{ reviewDialog.kyc?.merchantName }}</el-descriptions-item>
        <el-descriptions-item label="商户号">{{ reviewDialog.kyc?.merchantNo }}</el-descriptions-item>
        <el-descriptions-item label="材料">{{ reviewDialog.kyc?.docsOk === 1 ? '齐全' : '缺材料' }}</el-descriptions-item>
        <el-descriptions-item label="UBO 数量">{{ reviewDialog.kyc?.uboCount }}</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="96px">
        <el-form-item label="风险等级">
          <el-radio-group v-model="reviewDialog.riskLevel">
            <el-radio label="LOW">低</el-radio>
            <el-radio label="MEDIUM">中</el-radio>
            <el-radio label="HIGH">高</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审核意见">
          <el-input v-model="reviewDialog.remark" type="textarea" :rows="2" placeholder="通过可不填，驳回必填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewDialog.open = false">取消</el-button>
        <el-button type="danger" :loading="reviewDialog.submitting" @click="reject">驳回</el-button>
        <el-button type="primary" :loading="reviewDialog.submitting" @click="approve">通过</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="screenDialog.open" title="名单筛查" width="460px">
      <el-form label-width="96px">
        <el-form-item label="主体类型">
          <el-select v-model="screenDialog.form.subjectType" style="width: 160px">
            <el-option label="商户" value="MERCHANT" />
            <el-option label="客户" value="CUSTOMER" />
          </el-select>
        </el-form-item>
        <el-form-item label="主体编号"><el-input v-model="screenDialog.form.subjectRef" /></el-form-item>
        <el-form-item label="主体名称">
          <el-input v-model="screenDialog.form.subjectName" placeholder="含 SANCTION / PEP / ADVERSE 会命中" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="screenDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="screenDialog.submitting" @click="submitScreen">筛查</el-button>
      </template>
    </el-dialog>
  </div>
</template>