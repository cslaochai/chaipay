<script setup>
import { onMounted, reactive, ref } from 'vue'
import auditApi from '@/api/audit'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { auditActionText, auditActionType, auditModuleText, time } from '@/lib/format'

const MODULES = ['MERCHANT', 'SETTLEMENT', 'PAYMENT', 'REFUND', 'RISK', 'REPORT',
  'DISPUTE', 'ACCOUNT', 'CHANNEL', 'FX', 'RECON', 'NOTIFY', 'SYSTEM',
  'CHAIPAY', 'LEDGER', 'ANOMALY', 'TICKET']

const loading = ref(false)
const logs = ref([])
const filter = reactive({ operator: '', module: '', result: '', keyword: '' })

// 服务端已按条件过滤，返回结果直接分页，不再二次过滤
const { page, size, total, rows } = usePager(logs)

async function load() {
  loading.value = true
  try {
    logs.value = await auditApi.logs({
      operator: filter.operator.trim() || undefined,
      module: filter.module || undefined,
      result: filter.result || undefined,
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
  filter.operator = ''
  filter.module = ''
  filter.result = ''
  filter.keyword = ''
  search()
}

const detail = ref(null)
const detailOpen = ref(false)

function openDetail(row) {
  detail.value = row
  detailOpen.value = true
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>操作审计</h2>
        <p class="sub">所有写接口自动留痕：谁、在什么时候、对哪个对象做了什么、结果如何。</p>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="操作人">
            <el-input v-model="filter.operator" clearable placeholder="账号，模糊匹配" style="width: 170px"
                      @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="模块">
            <el-select v-model="filter.module" clearable placeholder="全部模块" style="width: 140px">
              <el-option v-for="m in MODULES" :key="m" :label="auditModuleText(m)" :value="m" />
            </el-select>
          </el-form-item>
          <el-form-item label="结果">
            <el-select v-model="filter.result" clearable placeholder="全部" style="width: 120px">
              <el-option label="成功" value="SUCCESS" />
              <el-option label="失败" value="FAILED" />
            </el-select>
          </el-form-item>
          <el-form-item label="关键字">
            <el-input v-model="filter.keyword" clearable placeholder="对象号或参数" style="width: 200px"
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
        <h3>审计记录</h3>
        <span class="hint">共 {{ total }} 条，只保留最近 500 条</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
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
      审计由后端拦截器统一采集：只记 POST / PUT / PATCH / DELETE，GET 查询不入库；模块与动作从接口路径推导，
      请求参数里的密码、密钥类字段自动打码。运营动作带 X-Ops-Reason 时，人工原因会一并记进请求摘要。
      登录日志在「系统管理 · 登录日志」，一个记进门、一个记做事。
    </p>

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
