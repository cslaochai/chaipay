<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import systemApi from '@/api/system'
import { SUPER_ADMIN_CODE } from '@/lib/auth'

const loading = ref(false)
const saving = ref(false)
const roles = ref([])
const permissions = ref([])

const dialog = reactive({ open: false, mode: 'create', code: '' })
const formRef = ref()
const form = reactive({ roleCode: '', roleName: '', roleType: 'PLATFORM', remark: '', status: 'ENABLED' })

const permDialog = reactive({ open: false, roleCode: '', roleName: '' })
const treeRef = ref()
const checkedPerms = ref([])

const MODULE_LABELS = {
  dashboard: '总览', flow: '资金流向', payment: '交易', refund: '退款', anomaly: '异常交易',
  chaipay: '财付宝支付', merchant: '商户', settlement: '清算与结算', account: '支付账户',
  fx: '汇率与锁汇', recon: '对账', ledger: '账本', risk: '风控', dispute: '拒付争议',
  notify: '通知', channel: '通道', system: '系统管理', log: '日志', menu: '菜单入口',
  mch: '商户中心', agent: '代理服务', simulation: '跨境联调', ticket: '客服工单', report: '报表'
}

/** 角色类型：库里存 PLATFORM/MERCHANT/AGENT，界面一律显示中文 */
const ROLE_TYPES = [
  { value: 'PLATFORM', label: '平台角色', tag: 'primary' },
  { value: 'MERCHANT', label: '商户角色', tag: 'success' },
  { value: 'AGENT', label: '代理角色', tag: 'warning' }
]

function typeLabel(v) {
  return ROLE_TYPES.find(t => t.value === v)?.label || '平台角色'
}

function typeTag(v) {
  return ROLE_TYPES.find(t => t.value === v)?.tag || 'primary'
}

const rules = {
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
}

const treeData = computed(() => {
  const groups = new Map()
  for (const p of permissions.value) {
    const parent = p.parentCode || 'other'
    if (!groups.has(parent)) {
      groups.set(parent, {
        id: `G:${parent}`,
        label: MODULE_LABELS[parent] || parent,
        children: []
      })
    }
    groups.get(parent).children.push({ id: p.permCode, label: p.permName, permType: p.permType })
  }
  return [...groups.values()].filter(g => g.children.length)
})

/** 新增时的编码：沿用 HIS 的编号式（10001 起，往后顺延一个） */
const nextRoleCode = computed(() => {
  const max = roles.value
    .map(r => Number(r.roleCode))
    .filter(n => Number.isFinite(n))
    .reduce((a, b) => Math.max(a, b), 10004)
  return String(max + 1)
})

function statusType(status) {
  return status === 'ENABLED' ? 'success' : 'info'
}

async function load() {
  loading.value = true
  try {
    roles.value = await systemApi.roles()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.mode = 'create'
  dialog.code = ''
  Object.assign(form, {
    roleCode: nextRoleCode.value, roleName: '', roleType: 'PLATFORM', remark: '', status: 'ENABLED'
  })
  dialog.open = true
}

function openEdit(row) {
  dialog.mode = 'edit'
  dialog.code = row.roleCode
  Object.assign(form, {
    roleCode: row.roleCode,
    roleName: row.roleName,
    roleType: row.roleType || 'PLATFORM',
    remark: row.remark || '',
    status: row.status
  })
  dialog.open = true
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = { ...form }
    if (dialog.mode === 'create') {
      await systemApi.createRole(payload)
      ElMessage.success('角色已创建')
    } else {
      await systemApi.updateRole(dialog.code, payload)
      ElMessage.success('角色已更新')
    }
    dialog.open = false
    await load()
  } finally {
    saving.value = false
  }
}

async function openPerm(row) {
  permDialog.roleCode = row.roleCode
  permDialog.roleName = row.roleName
  checkedPerms.value = [...(row.permCodes || [])]
  permDialog.open = true
  await nextTick()
  treeRef.value?.setCheckedKeys(checkedPerms.value)
}

async function savePerms() {
  const checked = treeRef.value?.getCheckedKeys() || []
  const permCodes = checked.filter(k => !String(k).startsWith('G:'))
  if (!permCodes.length) {
    ElMessage.warning('至少保留一个权限')
    return
  }
  await systemApi.saveRolePermissions(permDialog.roleCode, permCodes)
  permDialog.open = false
  ElMessage.success('权限已保存，下一次请求即生效')
  await load()
}

onMounted(async () => {
  await Promise.all([load(), systemApi.permissions().then(data => { permissions.value = data })])
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>角色权限</h2>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button v-perm="'system:role:edit'" type="primary" @click="openCreate">新增角色</el-button>
      </div>
    </div>

    <el-card class="table-card" shadow="never">
      <el-table v-loading="loading" :data="roles" size="small" stripe>
        <el-table-column prop="roleCode" label="角色编码" width="110" />
        <el-table-column label="角色名称" width="170">
          <template #default="{ row }">
            {{ row.roleName }}
            <el-tag v-if="row.roleCode === SUPER_ADMIN_CODE" size="small" effect="plain" type="info">内置</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="角色类型" width="110">
          <template #default="{ row }">
            <el-tag :type="typeTag(row.roleType)" size="small">{{ typeLabel(row.roleType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ row.status === 'ENABLED' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="userCount" label="用户数" width="90" align="right" />
        <el-table-column label="权限点" width="100" align="right">
          <template #default="{ row }">
            <span class="num">{{ (row.permCodes || []).length }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="说明" min-width="240" show-overflow-tooltip />
        <el-table-column fixed="right" label="操作" width="180">
          <template #default="{ row }">
            <el-button v-perm="'system:role:edit'" link size="small" type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="row.roleCode !== SUPER_ADMIN_CODE"
              v-perm="'system:role:edit'"
              link
              size="small"
              type="primary"
              @click="openPerm(row)"
            >分配权限</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog.open" :title="dialog.mode === 'create' ? '新增角色' : '编辑角色'" width="500px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-form-item label="角色编码" prop="roleCode">
          <el-input v-model="form.roleCode" disabled placeholder="新增时系统自动生成" />
        </el-form-item>
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="form.roleName" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="角色类型">
          <el-select v-model="form.roleType" style="width: 100%">
            <el-option v-for="t in ROLE_TYPES" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="角色说明">
          <el-input v-model="form.remark" maxlength="200" :rows="3" show-word-limit type="textarea" placeholder="请输入角色说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :loading="saving" type="primary" @click="submit">确定</el-button>
        <el-button @click="dialog.open = false">取消</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="permDialog.open" :title="`分配权限 · ${permDialog.roleName}`" width="620px" destroy-on-close>
      <el-tree
        ref="treeRef"
        :data="treeData"
        :default-checked-keys="checkedPerms"
        :props="{ label: 'label', children: 'children' }"
        class="perm-tree"
        node-key="id"
        show-checkbox
      />
      <template #footer>
        <el-button type="primary" @click="savePerms">确定</el-button>
        <el-button @click="permDialog.open = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.perm-tree {
  max-height: 460px;
  overflow: auto;
  padding: 8px;
  border: 1px solid var(--his-line);
  border-radius: 6px;
}
</style>
