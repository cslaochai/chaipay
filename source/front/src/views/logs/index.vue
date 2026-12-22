<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import auditApi from '@/api/audit'
import systemApi from '@/api/system'
import { hasPerm } from '@/lib/auth'
import { auditActionText, auditActionType, auditModuleText, time } from '@/lib/format'

const MODULES = ['MERCHANT', 'SETTLEMENT', 'PAYMENT', 'REFUND', 'RISK', 'REPORT',
  'DISPUTE', 'ACCOUNT', 'CHANNEL', 'FX', 'RECON', 'NOTIFY', 'SYSTEM',
  'CHAIPAY', 'LEDGER', 'ANOMALY', 'TICKET']

/** 两个页签对应两个权限码：只有登录日志权的岗位只看到第一个页签，反之亦然 */
const canLogin = computed(() => hasPerm('system:log:view'))
const canAudit = computed(() => hasPerm('audit:view'))
const tab = ref('login')

/* ---------- 登录日志：服务端分页 ---------- */
const loginLoading = ref(false)
const loginRows = ref([])
const loginPage = ref(1)
const loginSize = ref(20)
const loginTotal = ref(0)
const loginFilter = reactive({ username: '', result: '' })

async function loadLogin() {
  loginLoading.value = true
  try {
    const res = await systemApi.loginLogPage({
      username: loginFilter.username.trim() || undefined,
      result: loginFilter.result || undefined,
      pageNum: loginPage.value,
      pageSize: loginSize.value
    })
    loginRows.value = res.list || []
    loginTotal.value = Number(res.total || 0)
  } finally {
    loginLoading.value = false
  }
}

/* ---------- 操作审计：服务端分页 ---------- */
const auditLoading = ref(false)
const auditRows = ref([])
const auditPage = ref(1)
const auditSize = ref(20)
const auditTotal = ref(0)
const auditFilter = reactive({ operator: '', module: '', result: '', keyword: '' })

async function loadAudit() {
  auditLoading.value = true
  try {
    const res = await auditApi.logPage({
      operator: auditFilter.operator.trim() || undefined,
      module: auditFilter.module || undefined,
      result: auditFilter.result || undefined,
      keyword: auditFilter.keyword.trim() || undefined,
      pageNum: auditPage.value,
      pageSize: auditSize.value
    })
    auditRows.value = res.list || []
    auditTotal.value = Number(res.total || 0)
  } finally {
    auditLoading.value = false
  }
}

function load() {
  return tab.value === 'login' ? loadLogin() : loadAudit()
}

/** 查询与刷新语义不同：查询回到第一页，刷新留在当前页 */
function search() {
  if (tab.value === 'login') loginPage.value = 1
  else auditPage.value = 1
  load()
}

function changeLoginPage(p) {
  loginPage.value = p
  loadLogin()
}

function changeLoginSize(s) {
  loginSize.value = s
  loginPage.value = 1
  loadLogin()
}

function changeAuditPage(p) {
  auditPage.value = p
  loadAudit()
}

function changeAuditSize(s) {
  auditSize.value = s
  auditPage.value = 1
  loadAudit()
}

function reset() {
  if (tab.value === 'login') {
    loginFilter.username = ''
    loginFilter.result = ''
  } else {
    auditFilter.operator = ''
    auditFilter.module = ''
    auditFilter.result = ''
    auditFilter.keyword = ''
  }
  search()
}

/* ---------- 审计详情 ---------- */
const detail = ref(null)
const detailOpen = ref(false)

function openDetail(row) {
  detail.value = row
  detailOpen.value = true
}

onMounted(() => {
  tab.value = canLogin.value ? 'login' : 'audit'
  load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>日志</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form v-if="tab === 'login'" :inline="true" @submit.prevent>
          <el-form-item label="登录名">
            <el-input v-model="loginFilter.username" clearable placeholder="模糊匹配" style="width: 200px"
                      @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="结果">
            <el-select v-model="loginFilter.result" clearable placeholder="全部" style="width: 140px">
              <el-option label="成功" value="SUCCESS" />
              <el-option label="失败" value="FAIL" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loginLoading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>

        <el-form v-else :inline="true" @submit.prevent>
          <el-form-item label="操作人">
            <el-input v-model="auditFilter.operator" clearable placeholder="登录名，模糊匹配" style="width: 170px"
                      @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="模块">
            <el-select v-model="auditFilter.module" clearable placeholder="全部模块" style="width: 140px">
              <el-option v-for="m in MODULES" :key="m" :label="auditModuleText(m)" :value="m" />
            </el-select>
          </el-form-item>
          <el-form-item label="结果">
            <el-select v-model="auditFilter.result" clearable placeholder="全部" style="width: 120px">
              <el-option label="成功" value="SUCCESS" />
              <el-option label="失败" value="FAILED" />
            </el-select>
          </el-form-item>
          <el-form-item label="关键字">
            <el-input v-model="auditFilter.keyword" clearable placeholder="对象号或参数" style="width: 200px"
                      @keyup.enter="search" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="auditLoading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card tabs-card" shadow="never">
      <el-tabs v-model="tab" @tab-change="load">
        <el-tab-pane v-if="canLogin" label="登录日志" name="login">
          <el-table v-loading="loginLoading" :data="loginRows" size="small" stripe>
            <el-table-column label="登录时间" width="170">
              <template #default="{ row }"><span class="mono">{{ row.loggedAt }}</span></template>
            </el-table-column>
            <el-table-column class-name="font-mono" prop="username" label="登录名" width="140" />
            <el-table-column label="结果" width="90">
              <template #default="{ row }">
                <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" size="small">
                  {{ row.result === 'SUCCESS' ? '成功' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column class-name="font-mono" prop="ip" label="IP" width="150" />
            <el-table-column prop="message" label="说明" min-width="240" show-overflow-tooltip />
            <el-table-column prop="userAgent" label="浏览器" min-width="260" show-overflow-tooltip>
              <template #default="{ row }"><span class="muted">{{ row.userAgent || '—' }}</span></template>
            </el-table-column>
          </el-table>

          <div class="list-footer">
            <ListPager
              :current-page="loginPage"
              :page-size="loginSize"
              :total="loginTotal"
              @current-change="changeLoginPage"
              @size-change="changeLoginSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="canAudit" label="操作审计" name="audit">
          <el-table v-loading="auditLoading" :data="auditRows" size="small" stripe>
            <el-table-column label="操作时间" width="168">
              <template #default="{ row }"><span class="mono">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column prop="operator" label="操作人" width="130">
              <template #default="{ row }"><span class="font-mono">{{ row.operator }}</span></template>
            </el-table-column>
            <el-table-column label="模块" width="96">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ auditModuleText(row.module) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="动作" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="auditActionType(row.action)">{{ auditActionText(row.action) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="对象编号" min-width="200">
              <template #default="{ row }">
                <span class="font-mono">{{ row.targetNo }}</span>
              </template>
            </el-table-column>
            <el-table-column label="结果" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.result === 'SUCCESS' ? 'success' : 'danger'">
                  {{ row.result === 'SUCCESS' ? '成功' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="IP" width="130">
              <template #default="{ row }"><span class="muted">{{ row.clientIp || '—' }}</span></template>
            </el-table-column>
            <el-table-column label="请求摘要" min-width="260" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="muted">{{ row.afterDigest || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="70">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="list-footer">
            <ListPager
              :current-page="auditPage"
              :page-size="auditSize"
              :total="auditTotal"
              @current-change="changeAuditPage"
              @size-change="changeAuditSize"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="detailOpen" title="审计详情" width="680px">
      <el-descriptions v-if="detail" :column="2" border size="small">
        <el-descriptions-item label="日志号" :span="2">
          <span class="font-mono">{{ detail.logNo }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="操作时间">{{ time(detail.createdAt) }}</el-descriptions-item>
        <el-descriptions-item label="结果">
          <el-tag size="small" :type="detail.result === 'SUCCESS' ? 'success' : 'danger'">
            {{ detail.result === 'SUCCESS' ? '成功' : '失败' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="操作人">{{ detail.operator }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ detail.operatorRole || '—' }}</el-descriptions-item>
        <el-descriptions-item label="模块">{{ auditModuleText(detail.module) }}</el-descriptions-item>
        <el-descriptions-item label="动作">{{ auditActionText(detail.action) }}</el-descriptions-item>
        <el-descriptions-item label="对象类型">{{ auditModuleText(detail.targetType) }}</el-descriptions-item>
        <el-descriptions-item label="对象编号">
          <span class="font-mono">{{ detail.targetNo }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="客户端 IP" :span="2">{{ detail.clientIp || '—' }}</el-descriptions-item>
        <el-descriptions-item label="变更前摘要" :span="2">{{ detail.beforeDigest || '—' }}</el-descriptions-item>
        <el-descriptions-item label="请求摘要" :span="2">
          <div class="digest">{{ detail.afterDigest || '—' }}</div>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.digest {
  font-family: var(--font-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
  font-size: 12px;
  line-height: 1.6;
  word-break: break-all;
  white-space: pre-wrap;
  max-height: 220px;
  overflow: auto;
}
</style>