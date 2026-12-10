<script setup>
import { onMounted, ref } from 'vue'
import systemApi from '@/api/system'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'

const loading = ref(false)
const list = ref([])
const username = ref('')
const result = ref('')

const { page, size, total, rows } = usePager(list)

async function load() {
  loading.value = true
  try {
    list.value = await systemApi.loginLogs({
      username: username.value.trim() || undefined,
      result: result.value || undefined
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
  username.value = ''
  result.value = ''
  search()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>登录日志</h2>
        <p class="page-sub">保留最近 200 条登录成功与失败记录，用于排查账号锁定与异常 IP</p>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="登录名">
            <el-input v-model="username" clearable placeholder="模糊匹配" style="width: 200px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="结果">
            <el-select v-model="result" clearable placeholder="全部" style="width: 140px">
              <el-option label="成功" value="SUCCESS" />
              <el-option label="失败" value="FAIL" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="时间" width="170">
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
  </div>
</template>
