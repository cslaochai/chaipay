<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import systemApi from '@/api/system'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const keyword = ref('')
const roles = ref([])

const { page, size, total, rows } = usePager(list)

const dialog = reactive({ open: false, mode: 'create', id: null })
const formRef = ref()
const form = reactive({
  username: '',
  realName: '',
  mobile: '',
  dept: '',
  roleCodes: [],
  status: 'ACTIVE',
  password: ''
})

const pwdDialog = reactive({ open: false, id: null, username: '' })
const pwdRef = ref()
const pwdForm = reactive({ password: '', confirm: '' })

const statusOptions = [
  { value: 'ACTIVE', label: '正常' },
  { value: 'LOCKED', label: '锁定' },
  { value: 'DISABLED', label: '停用' }
]

const rules = {
  username: [
    { required: true, message: '请输入登录名', trigger: 'blur' },
    { pattern: /^[a-zA-Z][a-zA-Z0-9_]{2,39}$/, message: '字母开头，3-40 位字母数字下划线', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  roleCodes: [{ required: true, type: 'array', min: 1, message: '至少选择一个角色', trigger: 'change' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 8, max: 64, message: '长度 8-64 位', trigger: 'blur' }
  ]
}

const pwdRules = {
  password: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 8, max: 64, message: '长度 8-64 位', trigger: 'blur' }
  ],
  confirm: [
    { required: true, message: '请再次输入', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== pwdForm.password) callback(new Error('两次输入不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

const roleOptions = computed(() => roles.value.filter(r => r.status === 'ENABLED' && r.roleType === 'PLATFORM'))

const SUBJECT_TYPES = { PLATFORM: '平台', MERCHANT: '商户', AGENT: '代理' }

function subjectLabel(v) {
  return SUBJECT_TYPES[v] || '平台'
}

function subjectTag(v) {
  return { PLATFORM: 'primary', MERCHANT: 'success', AGENT: 'warning' }[v] || 'primary'
}

function statusType(status) {
  return { ACTIVE: 'success', LOCKED: 'warning', DISABLED: 'info' }[status] || 'info'
}

function statusText(status) {
  return { ACTIVE: '正常', LOCKED: '锁定', DISABLED: '停用' }[status] || status
}

async function load() {
  loading.value = true
  try {
    list.value = await systemApi.users(keyword.value.trim() || undefined)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function openCreate() {
  dialog.mode = 'create'
  dialog.id = null
  Object.assign(form, {
    username: '', realName: '', mobile: '', dept: '', roleCodes: ['10002'], status: 'ACTIVE', password: ''
  })
  dialog.open = true
}

function openEdit(row) {
  dialog.mode = 'edit'
  dialog.id = row.id
  Object.assign(form, {
    username: row.username,
    realName: row.realName,
    mobile: row.mobile || '',
    dept: row.dept || '',
    roleCodes: [...(row.roleCodes || [])],
    status: row.status,
    password: ''
  })
  dialog.open = true
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      username: form.username.trim(),
      realName: form.realName.trim(),
      mobile: form.mobile.trim(),
      dept: form.dept.trim(),
      roleCodes: form.roleCodes,
      status: form.status,
      password: form.password
    }
    if (dialog.mode === 'create') {
      await systemApi.createUser(payload)
      ElMessage.success('用户已创建')
    } else {
      const { password, ...rest } = payload
      await systemApi.updateUser(dialog.id, rest)
      ElMessage.success('用户已更新')
    }
    dialog.open = false
    await load()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const action = next === 'ACTIVE' ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确认${action}账号 ${row.username}？`, `${action}账号`, {
      confirmButtonText: action,
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await systemApi.updateUserStatus(row.id, next)
  ElMessage.success(`已${action}`)
  await load()
}

function openReset(row) {
  pwdDialog.id = row.id
  pwdDialog.username = row.username
  pwdForm.password = ''
  pwdForm.confirm = ''
  pwdDialog.open = true
}

async function submitReset() {
  const valid = await pwdRef.value?.validate().catch(() => false)
  if (!valid) return
  await systemApi.resetPassword(pwdDialog.id, pwdForm.password)
  pwdDialog.open = false
  ElMessage.success('密码已重置，请通知本人尽快修改')
}

onMounted(async () => {
  await Promise.all([load(), systemApi.roles().then(data => { roles.value = data })])
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>用户管理</h2>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button v-perm="'system:user:edit'" type="primary" @click="openCreate">新增用户</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="关键字">
            <el-input v-model="keyword" clearable placeholder="登录名 / 姓名" style="width: 220px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="keyword = ''; search()">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="username" label="登录名" width="140" />
        <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column prop="dept" label="部门" width="130" />
        <el-table-column label="归属" width="180">
          <template #default="{ row }">
            <el-tag :type="subjectTag(row.subjectType)" size="small" effect="plain">{{ subjectLabel(row.subjectType) }}</el-tag>
            <span v-if="row.subjectNo" class="subject-no">{{ row.subjectNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="角色" min-width="220">
          <template #default="{ row }">
            <el-tag v-for="(name, idx) in row.roleNames" :key="idx" class="role-tag" effect="plain" size="small">
              {{ name }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="165">
          <template #default="{ row }">
            <span class="muted">{{ row.lastLoginAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="loginCount" label="登录次数" width="95" align="right" />
        <el-table-column label="创建时间" width="165">
          <template #default="{ row }"><span class="muted">{{ row.createdAt }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="210">
          <template #default="{ row }">
            <el-button v-perm="'system:user:edit'" link size="small" type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-perm="'system:user:edit'" link size="small" type="primary" @click="openReset(row)">重置密码</el-button>
            <el-button
              v-perm="'system:user:edit'"
              link
              size="small"
              :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
              @click="toggleStatus(row)"
            >
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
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

    <el-dialog v-model="dialog.open" :title="dialog.mode === 'create' ? '新增用户' : '编辑用户'" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="登录名" prop="username">
          <el-input v-model="form.username" :disabled="dialog.mode === 'edit'" placeholder="字母开头，3-40 位" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" placeholder="真实姓名" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.mobile" maxlength="20" placeholder="选填" />
        </el-form-item>
        <el-form-item label="部门">
          <el-input v-model="form.dept" maxlength="60" placeholder="如：运营中心" />
        </el-form-item>
        <el-form-item label="角色" prop="roleCodes">
          <el-select v-model="form.roleCodes" multiple placeholder="可多选" style="width: 100%">
            <el-option v-for="r in roleOptions" :key="r.roleCode" :label="`${r.roleName}（${r.roleCode}）`" :value="r.roleCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio v-for="s in statusOptions" :key="s.value" :value="s.value">{{ s.label }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="dialog.mode === 'create'" label="初始密码" prop="password">
          <el-input v-model="form.password" autocomplete="new-password" placeholder="至少 8 位" show-password type="password" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button :loading="saving" type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pwdDialog.open" :title="`重置密码 · ${pwdDialog.username}`" width="440px" destroy-on-close>
      <el-form ref="pwdRef" :model="pwdForm" :rules="pwdRules" label-width="86px">
        <el-form-item label="新密码" prop="password">
          <el-input v-model="pwdForm.password" autocomplete="new-password" show-password type="password" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirm">
          <el-input v-model="pwdForm.confirm" autocomplete="new-password" show-password type="password" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialog.open = false">取消</el-button>
        <el-button type="primary" @click="submitReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.role-tag {
  margin: 0 6px 4px 0;
}

.subject-no {
  margin-left: 6px;
  font-size: 12px;
  color: #6b7280;
}
</style>
