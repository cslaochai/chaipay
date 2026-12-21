<script setup>
import { onMounted, reactive, ref } from 'vue'
import agentApi from '@/api/agentAdmin'
import { money, countryText, statusText, statusType, time } from '@/lib/format'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const agents = ref([])
const filter = reactive({ agentNo: '', keyword: '' })

async function loadAgents() {
  agents.value = await agentApi.agents()
}

async function load() {
  loading.value = true
  try {
    const res = await agentApi.merchants({
      pageNum: page.value,
      pageSize: size.value,
      agentNo: filter.agentNo || undefined,
      keyword: filter.keyword.trim() || undefined
    })
    rows.value = res.list || []
    total.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filter.agentNo = ''
  filter.keyword = ''
  page.value = 1
  load()
}

function changePage(p) {
  page.value = p
  load()
}

function changeSize(s) {
  size.value = s
  page.value = 1
  load()
}

onMounted(async () => {
  await loadAgents()
  await load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>名下商户</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="代理">
            <el-select v-model="filter.agentNo" clearable filterable placeholder="全部代理" style="width: 230px" @change="search">
              <el-option v-for="a in agents" :key="a.agentNo" :label="`${a.agentName}（${a.agentNo}）`" :value="a.agentNo" />
            </el-select>
          </el-form-item>
          <el-form-item label="商户">
            <el-input v-model="filter.keyword" clearable placeholder="商户号 / 名称" style="width: 220px" @keyup.enter="search" />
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
        <h3>绑定商户</h3>
        <span class="hint">共 {{ total }} 户</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="商户" min-width="240">
          <template #default="{ row }">
            <div class="name">{{ row.merchantName || '-' }}</div>
            <div class="mono sub">{{ row.merchantNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="注册地" width="120">
          <template #default="{ row }">{{ countryText(row.country) }}</template>
        </el-table-column>
        <el-table-column label="商户状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.merchantStatus)">{{ statusText(row.merchantStatus) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="所属代理" min-width="200">
          <template #default="{ row }">
            <div>{{ row.agentName || '-' }}</div>
            <div class="mono sub">{{ row.agentNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="绑定时间" width="170">
          <template #default="{ row }"><span class="muted">{{ time(row.bindAt) }}</span></template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :page-sizes="[20, 50, 100]"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="changePage"
          @size-change="changeSize"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.name {
  font-size: 13px;
  font-weight: 600;
  color: #1b2a3a;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 11px;
}

.sub {
  margin-top: 2px;
  color: #9bb0c2;
}

.list-footer {
  display: flex;
  justify-content: flex-end;
  padding-top: 12px;
}
</style>
