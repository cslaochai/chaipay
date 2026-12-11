<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import reportApi from '@/api/report'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { reportCategoryText, statusText, statusType, time } from '@/lib/format'

const templates = ref([])
const instances = ref([])
const selected = ref('')
const range = ref([])
const generating = ref(false)
const loading = ref(false)

const { page, size, total, rows } = usePager(instances)

function templateName(no) {
  const hit = templates.value.find(t => t.templateNo === no)
  return hit ? hit.templateName : no
}

async function loadTemplates() {
  templates.value = await reportApi.templates()
  if (!selected.value && templates.value.length) {
    selected.value = templates.value[0].templateNo
  }
}

async function loadInstances() {
  loading.value = true
  try {
    instances.value = await reportApi.instances()
  } finally {
    loading.value = false
  }
}

async function generate() {
  if (!selected.value) return ElMessage.warning('请选择报表模板')
  generating.value = true
  try {
    const params = { templateNo: selected.value }
    if (range.value && range.value.length === 2) {
      params.from = range.value[0]
      params.to = range.value[1]
    }
    const instance = await reportApi.generate(params)
    if (instance.status === 'FAILED') {
      ElMessage.error('生成失败，检查该分类是否已开放在线生成')
    } else {
      ElMessage.success('已生成，可在下方下载中心取文件')
    }
    await loadInstances()
  } finally {
    generating.value = false
  }
}

async function download(row) {
  const blob = await reportApi.download(row.instanceNo)
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${row.instanceNo}.csv`
  link.click()
  URL.revokeObjectURL(url)
}

onMounted(async () => {
  await Promise.all([loadTemplates(), loadInstances()])
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>报表中心</h2>
        <p class="sub">交易、结算、手续费三类口径在线出 CSV，生成记录留在下载中心，财务与运营按同一份底稿对数。</p>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="报表模板">
            <el-select v-model="selected" style="width: 220px">
              <el-option
                v-for="t in templates"
                :key="t.templateNo"
                :label="t.templateName"
                :value="t.templateNo"
                :disabled="t.status !== 'ENABLED'"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="日期区间">
            <el-date-picker
              v-model="range"
              type="daterange"
              value-format="YYYY-MM-DD"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              style="width: 260px"
            />
          </el-form-item>
          <el-form-item>
            <el-button v-perm="'report:export'" type="primary" :loading="generating" @click="generate">生成报表</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button :loading="loading" @click="loadInstances">刷新</el-button>
        </div>
      </div>
    </el-card>

    <div class="tpl-grid">
      <div
        v-for="t in templates"
        :key="t.templateNo"
        class="tpl-item"
        :class="{ active: selected === t.templateNo }"
        @click="selected = t.templateNo"
      >
        <div class="tpl-name">{{ t.templateName }}</div>
        <div class="tpl-meta">
          <el-tag size="small" effect="plain">{{ reportCategoryText(t.category) }}</el-tag>
          <span class="font-mono">{{ t.templateNo }}</span>
        </div>
        <div class="tpl-src">{{ t.dataSource }}</div>
      </div>
    </div>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>下载中心</h3>
        <span class="hint">共 {{ total }} 条</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="实例号" width="200">
          <template #default="{ row }"><span class="font-mono">{{ row.instanceNo }}</span></template>
        </el-table-column>
        <el-table-column label="模板" min-width="200">
          <template #default="{ row }">
            <div>{{ templateName(row.templateNo) }}</div>
            <div class="muted font-mono">{{ row.templateNo }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="params" label="生成参数" min-width="200" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="生成时间" width="170">
          <template #default="{ row }"><span class="muted">{{ time(row.generatedAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="90">
          <template #default="{ row }">
            <el-button v-if="row.status === 'READY'" v-perm="'report:export'" link type="primary" size="small" @click="download(row)">下载</el-button>
            <span v-else class="muted">-</span>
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
      报表按模板取数，单次上限 5000 行；文件带 BOM，Excel 直接打开不乱码。
      交易与手续费报表按创建时间过滤，结算报表按结算日过滤。
    </p>
  </div>
</template>

<style scoped>
.tpl-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.tpl-item {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 14px 16px;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.tpl-item:hover {
  border-color: var(--his-primary);
}

.tpl-item.active {
  border-color: var(--his-primary);
  box-shadow: 0 0 0 3px rgba(18, 105, 181, 0.1);
}

.tpl-name {
  font-size: 15px;
  font-weight: 600;
}

.tpl-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--muted);
}

.tpl-src {
  margin-top: 6px;
  font-size: 12px;
  color: var(--muted);
}
</style>
