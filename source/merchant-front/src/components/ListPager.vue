<script setup>
import { computed } from 'vue'
import { PAGE_SIZES } from '@/lib/pagination'

/**
 * 全站列表底部分页。样式、尺寸、布局只在这里定，页面不再各写一套。
 *
 * 属性名与 el-pagination 保持一致（currentPage / pageSize / total，事件 current-change / size-change），
 * 所以页面从 el-pagination 换过来只要删掉 layout、page-sizes、background、small 即可。
 * 条数档位统一取 lib/pagination.js 的 PAGE_SIZES；抽屉等窄容器传 simple 只留页码。
 */
const props = defineProps({
  total: { type: Number, default: 0 },
  currentPage: { type: Number, default: 1 },
  pageSize: { type: Number, default: PAGE_SIZES[0] },
  sizes: { type: Array, default: () => PAGE_SIZES },
  simple: { type: Boolean, default: false },
})

const emit = defineEmits(['update:currentPage', 'update:pageSize', 'current-change', 'size-change'])

const layout = computed(() => {
  if (props.simple) return 'prev, pager, next'
  if (!props.sizes || props.sizes.length === 0) return 'total, prev, pager, next, jumper'
  return 'total, sizes, prev, pager, next, jumper'
})

// 页码受控：翻页时把新页码回写给父组件（v-model:current-page 生效），再通知去加载数据
function onPage(value) {
  emit('update:currentPage', value)
  emit('current-change', value)
}

function onSize(value) {
  emit('update:pageSize', value)
  emit('size-change', value)
}
</script>

<template>
  <el-pagination
    class="list-pager"
    background
    :layout="layout"
    :total="total"
    :current-page="currentPage"
    :page-size="pageSize"
    :page-sizes="sizes"
    @current-change="onPage"
    @size-change="onSize"
  />
</template>
