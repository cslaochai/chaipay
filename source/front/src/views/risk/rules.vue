<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import riskRuleApi from '@/api/riskRule'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { hasPerm } from '@/lib/auth'
import { riskActionText, riskActionType, riskRuleGroupText, time } from '@/lib/format'

/** 规则维护是写动作：没有 risk:rule 的岗位（含平台管理员）只能看，新建/编辑/启停都收起 */
const canEditRule = computed(() => hasPerm('risk:rule'))

const GROUPS = [
  { value: 'FRAUD', label: '欺诈' },
  { value: 'AML', label: '反洗钱' },
  { value: 'CREDIT', label: '信用' },
  { value: 'LIMIT', label: '限额' },
  { value: 'LIST', label: '名单' }
]

const ACTIONS = [
  { value: 'PASS', label: '放行' },
  { value: 'REVIEW', label: '人工复核' },
  { value: 'REJECT', label: '拒绝' },
  { value: 'CHALLENGE_3DS', label: '强制 3DS' }
]

const loading = ref(false)
const saving = ref(false)
const rules = ref([])
const filter = reactive({ group: '' })

const filtered = computed(() =>
  filter.group ? rules.value.filter(r => r.ruleGroup === filter.group) : rules.value
)
const { page, size, total, rows } = usePager(filtered)

async function load() {
  loading.value = true
  try {
    rules.value = await riskRuleApi.list()
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
}

function reset() {
  filter.group = ''
  search()
}

/* ---------------- 新增 / 编辑 ---------------- */

const dialogOpen = ref(false)
const form = reactive({
  ruleNo: '',
  ruleName: '',
  ruleGroup: 'FRAUD',
  expression: 'amount > 20000',
  action: 'REVIEW',
  priority: 100
})
const trial = reactive({ amount: 15000, country: '', cardBin: '' })
const trialResult = ref('')
const trialLoading = ref(false)

function openCreate() {
  form.ruleNo = ''
  form.ruleName = ''
  form.ruleGroup = 'FRAUD'
  form.expression = 'amount > 20000'
  form.action = 'REVIEW'
  form.priority = 100
  trial.amount = 15000
  trial.country = ''
  trial.cardBin = ''
  trialResult.value = ''
  dialogOpen.value = true
}

function openEdit(row) {
  form.ruleNo = row.ruleNo
  form.ruleName = row.ruleName
  form.ruleGroup = row.ruleGroup
  form.expression = row.expression
  form.action = row.action
  form.priority = row.priority
  trial.amount = 15000
  trial.country = ''
  trial.cardBin = ''
  trialResult.value = ''
  dialogOpen.value = true
}

async function runTrial() {
  if (!form.expression) return
  trialLoading.value = true
  try {
    const hit = await riskRuleApi.test({
      expression: form.expression,
      amount: trial.amount,
      country: trial.country || undefined,
      cardBin: trial.cardBin || undefined
    })
    trialResult.value = hit ? '命中' : '不命中'
  } finally {
    trialLoading.value = false
  }
}

async function submit() {
  if (!form.ruleName) return ElMessage.warning('请填写规则名称')
  if (!form.expression) return ElMessage.warning('请填写规则表达式')
  saving.value = true
  try {
    await riskRuleApi.save({
      ruleNo: form.ruleNo || undefined,
      ruleName: form.ruleName.trim(),
      ruleGroup: form.ruleGroup,
      expression: form.expression.trim(),
      action: form.action,
      priority: form.priority
    })
    ElMessage.success(form.ruleNo ? '已生成新版本，旧版本自动停用' : '规则已创建')
    dialogOpen.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function onToggle(row) {
  try {
    await riskRuleApi.toggle(row.ruleNo)
    ElMessage.success(row.enabled ? '规则已停用' : '规则已启用')
    await load()
  } catch (e) {
    await load()
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>风控规则</h2>
        <p class="sub">运营配阈值，收单前按优先级逐条求值，第一条命中即按动作放行、复核、拒绝或强制 3DS。</p>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="规则分组">
            <el-select v-model="filter.group" clearable placeholder="全部分组" style="width: 150px" @change="search">
              <el-option v-for="g in GROUPS" :key="g.value" :label="g.label" :value="g.value" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button :loading="loading" @click="load">刷新</el-button>
          <el-button v-perm="'risk:rule'" type="primary" @click="openCreate">新建规则</el-button>
        </div>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>规则列表</h3>
        <span class="hint">共 {{ total }} 条，同一规则号只显示当前版本</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="规则号" width="190">
          <template #default="{ row }"><span class="font-mono">{{ row.ruleNo }}</span></template>
        </el-table-column>
        <el-table-column prop="ruleName" label="规则名称" min-width="180" show-overflow-tooltip />
        <el-table-column label="分组" width="100">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ riskRuleGroupText(row.ruleGroup) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="表达式" min-width="240">
          <template #default="{ row }"><span class="font-mono">{{ row.expression }}</span></template>
        </el-table-column>
        <el-table-column label="命中动作" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="riskActionType(row.action)">{{ riskActionText(row.action) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column align="right" prop="priority" label="优先级" width="90" />
        <el-table-column align="right" prop="version" label="版本" width="80" />
        <el-table-column label="启用" width="80">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled" :disabled="!canEditRule" size="small" @change="onToggle(row)" />
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button v-perm="'risk:rule'" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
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
      表达式用 && 连接条件，支持字段：amount（主单位金额）、country、cardBin、currency、riskLevel；
      金额支持 &gt; &lt; &gt;= &lt;= == !=，文本支持 in / == / !=。修改规则会生成新版本，旧版本停用但保留可追溯。
    </p>

    <el-dialog v-model="dialogOpen" :title="form.ruleNo ? '编辑风控规则' : '新建风控规则'" width="620px">
      <el-form label-width="96px">
        <el-form-item label="规则名称">
          <el-input v-model="form.ruleName" maxlength="80" placeholder="大额交易转人工复核" />
        </el-form-item>
        <el-form-item label="分组">
          <el-select v-model="form.ruleGroup" style="width: 180px">
            <el-option v-for="g in GROUPS" :key="g.value" :label="g.label" :value="g.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="表达式">
          <el-input v-model="form.expression" placeholder="amount > 20000 && country in (IR,KP)" />
        </el-form-item>
        <el-form-item label="命中动作">
          <el-select v-model="form.action" style="width: 180px">
            <el-option v-for="a in ACTIONS" :key="a.value" :label="a.label" :value="a.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="form.priority" :min="1" :max="9999" style="width: 160px" />
          <span class="muted" style="margin-left: 8px">数字小的先执行</span>
        </el-form-item>
        <el-form-item label="试算">
          <div class="trial-row">
            <el-input-number v-model="trial.amount" :min="0" :precision="2" style="width: 140px" />
            <el-input v-model="trial.country" placeholder="国家 US" style="width: 110px" />
            <el-input v-model="trial.cardBin" placeholder="卡 BIN" style="width: 130px" />
            <el-button :loading="trialLoading" @click="runTrial">试算</el-button>
            <el-tag v-if="trialResult" :type="trialResult === '命中' ? 'danger' : 'success'">{{ trialResult }}</el-tag>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.trial-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
</style>
