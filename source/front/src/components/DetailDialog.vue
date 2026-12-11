<script setup>
import { computed } from 'vue'

/**
 * 通用只读详情弹窗。
 * 列表页统一走「操作 → 详情」进入，弹窗只负责展示字段，不在里面塞业务动作。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '详情' },
  subject: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  status: { type: Object, default: null },
  fields: { type: Array, default: () => [] },
  width: { type: String, default: '560px' }
})

const emit = defineEmits(['update:modelValue'])

const open = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})
</script>

<template>
  <el-dialog v-model="open" :title="title" :width="width" top="8vh" destroy-on-close>
    <div class="detail-body">
      <div v-if="subject || subtitle || status" class="detail-head">
        <div>
          <div class="detail-title">{{ subject }}</div>
          <div v-if="subtitle" class="muted">{{ subtitle }}</div>
        </div>
        <el-tag v-if="status" :type="status.type || 'info'" effect="dark">{{ status.text }}</el-tag>
      </div>

      <div class="panel flat">
        <dl class="kv">
          <template v-for="(f, i) in fields" :key="i">
            <dt>{{ f.label }}</dt>
            <dd :class="{ num: f.mono, strong: f.strong }">{{ f.value === null || f.value === undefined || f.value === '' ? '-' : f.value }}</dd>
          </template>
        </dl>
      </div>

      <slot />
    </div>

    <template #footer>
      <div class="detail-footer">
        <div class="detail-footer-actions"><slot name="actions" /></div>
        <el-button size="small" @click="open = false">关闭</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.detail-body {
  padding: 0 0 4px;
}

.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 4px 0 14px;
}

.detail-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--his-text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  word-break: break-all;
}

.panel.flat {
  box-shadow: none;
  background: #fbfcfe;
}

.kv dd.strong {
  font-weight: 700;
}

.detail-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.detail-footer-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>