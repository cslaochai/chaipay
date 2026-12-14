<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import ops from '@/api/reconOps'
import { hasPerm } from '@/lib/auth'
import { time, statusType, statusText } from '@/lib/format'

const tab = ref('rules')

// ---------------------------------------------------------------- 规则
const rules = ref([])
const ruleDialog = reactive({
  open: false,
  form: { ruleNo: '', scope: 'CHANNEL', scopeRef: '', matchField: 'channelRef', toleranceMinor: 2, priority: 100, status: 'ENABLED' }
})
const canEdit = hasPerm('recon:rule')

async function loadRules() {
  rules.value = await ops.rules()
}

function editRule(row) {
  ruleDialog.form = {
    ruleNo: row.ruleNo, scope: row.scope, scopeRef: row.scopeRef, matchField: row.matchField,
    toleranceMinor: row.toleranceMinor, priority: row.priority, status: row.status
  }
  ruleDialog.open = true
}

async function saveRule() {
  if (Number(ruleDialog.form.toleranceMinor) > 100) {
    ElMessage.warning('容差上限 1 元（100 分），再大就是放过真差错')
    return
  }
  await ops.saveRule(ruleDialog.form)
  ElMessage.success('规则已保存')
  ruleDialog.open = false
  await loadRules()
}

async function toggleRule(row) {
  await ops.toggleRule(row.ruleNo)
  await loadRules()
}

// ---------------------------------------------------------------- 任务
const tasks = ref([])
const taskDate = ref('')

async function loadTasks() {
  tasks.value = await ops.tasks(taskDate.value || undefined)
}

async function runTask() {
  const task = await ops.runTask({ date: taskDate.value || undefined, scope: 'ALL', scopeRef: '*' })
  if (task.status === 'SUCCESS') {
    ElMessage.success('对账任务执行成功')
  } else {
    ElMessage.warning('任务已跑完，但结果为 ' + task.status + '，多半是当天没有可对账的成功流水')
  }
  await loadTasks()
}

// ---------------------------------------------------------------- 模板
const templates = ref([])
const templateDialog = reactive({
  open: false,
  form: { templateNo: '', templateName: '', fileType: 'CSV', delimiter: ',', encoding: 'UTF-8' }
})

async function loadTemplates() {
  templates.value = await ops.templates()
}

function editTemplate(row) {
  templateDialog.form = { ...row }
  templateDialog.open = true
}

async function saveTemplate() {
  await ops.saveTemplate(templateDialog.form)
  ElMessage.success('模板已保存')
  templateDialog.open = false
  await loadTemplates()
}

onMounted(async () => {
  await loadRules()
  await loadTasks()
  await loadTemplates()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h2>对账规则</h2></div>
      <div class="toolbar">
        <el-button type="primary" :disabled="!hasPerm('recon:run')" @click="runTask">立即对账</el-button>
        <el-button @click="loadRules(); loadTasks(); loadTemplates()">刷新</el-button>
      </div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="匹配规则" name="rules">
        <el-card shadow="never">
          <div class="card-head">
                        <el-button v-if="canEdit" size="small" type="primary" @click="ruleDialog.open = true">新增规则</el-button>
          </div>
          <el-table :data="rules" size="small" stripe>
            <el-table-column prop="ruleNo" label="规则号" min-width="170" />
            <el-table-column label="范围" width="220">
              <template #default="{ row }">{{ row.scope }} · {{ row.scopeRef }}</template>
            </el-table-column>
            <el-table-column prop="matchField" label="匹配字段" min-width="180" />
            <el-table-column label="容差" width="100">
              <template #default="{ row }">{{ row.toleranceMinor }} 分</template>
            </el-table-column>
            <el-table-column prop="priority" label="优先级" width="90" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'ENABLED' ? 'success' : 'info'">
                  {{ row.status === 'ENABLED' ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150">
              <template #default="{ row }">
                <template v-if="canEdit">
                  <el-button link type="primary" @click="editRule(row)">编辑</el-button>
                  <el-button link :type="row.status === 'ENABLED' ? 'warning' : 'success'" @click="toggleRule(row)">
                    {{ row.status === 'ENABLED' ? '停用' : '启用' }}
                  </el-button>
                </template>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="对账任务" name="tasks">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="对账日">
              <el-date-picker v-model="taskDate" value-format="YYYY-MM-DD" style="width: 150px" />
            </el-form-item>
            <el-form-item><el-button @click="loadTasks">查询</el-button></el-form-item>
          </el-form>
          <el-table :data="tasks" size="small" stripe>
            <el-table-column prop="taskNo" label="任务号" min-width="180" />
            <el-table-column prop="bizDate" label="对账日" width="120" />
            <el-table-column label="范围" width="150">
              <template #default="{ row }">{{ row.scope }} · {{ row.scopeRef }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="开始" width="170">
              <template #default="{ row }">{{ time(row.startedAt) }}</template>
            </el-table-column>
            <el-table-column label="结束" width="170">
              <template #default="{ row }">{{ time(row.finishedAt) }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="文件模板" name="templates">
        <el-card shadow="never">
          <div class="card-head">
                        <el-button v-if="canEdit" size="small" type="primary" @click="templateDialog.open = true">新增模板</el-button>
          </div>
          <el-table :data="templates" size="small" stripe>
            <el-table-column prop="templateNo" label="模板号" min-width="170" />
            <el-table-column prop="templateName" label="模板名称" min-width="200" />
            <el-table-column prop="fileType" label="类型" width="90" />
            <el-table-column prop="delimiter" label="分隔符" width="90" />
            <el-table-column prop="encoding" label="编码" width="100" />
            <el-table-column label="操作" width="90">
              <template #default="{ row }">
                <el-button v-if="canEdit" link type="primary" @click="editTemplate(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="ruleDialog.open" :title="ruleDialog.form.ruleNo ? '编辑规则' : '新增规则'" width="520px">
      <el-form label-width="90px" size="small">
        <el-form-item label="范围">
          <el-select v-model="ruleDialog.form.scope" style="width: 140px">
            <el-option label="通道" value="CHANNEL" />
            <el-option label="银行" value="BANK" />
            <el-option label="商户" value="MERCHANT" />
          </el-select>
        </el-form-item>
        <el-form-item label="范围取值"><el-input v-model="ruleDialog.form.scopeRef" placeholder="通道编码，如 CH_US_CARD" /></el-form-item>
        <el-form-item label="匹配字段">
          <el-select v-model="ruleDialog.form.matchField" style="width: 220px">
            <el-option label="通道流水号" value="channelRef" />
            <el-option label="流水号 + 金额" value="channelRef+amount" />
          </el-select>
        </el-form-item>
        <el-form-item label="容差（分）"><el-input-number v-model="ruleDialog.form.toleranceMinor" :min="0" :max="100" /></el-form-item>
        <el-form-item label="优先级"><el-input-number v-model="ruleDialog.form.priority" :min="1" :max="999" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleDialog.open = false">取消</el-button>
        <el-button type="primary" @click="saveRule">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="templateDialog.open" :title="templateDialog.form.templateNo ? '编辑模板' : '新增模板'" width="480px">
      <el-form label-width="90px" size="small">
        <el-form-item label="名称"><el-input v-model="templateDialog.form.templateName" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="templateDialog.form.fileType" style="width: 140px">
            <el-option label="CSV" value="CSV" />
            <el-option label="TXT" value="TXT" />
            <el-option label="XLSX" value="XLSX" />
          </el-select>
        </el-form-item>
        <el-form-item label="分隔符"><el-input v-model="templateDialog.form.delimiter" style="width: 100px" /></el-form-item>
        <el-form-item label="编码"><el-input v-model="templateDialog.form.encoding" style="width: 120px" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="templateDialog.open = false">取消</el-button>
        <el-button type="primary" @click="saveTemplate">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>