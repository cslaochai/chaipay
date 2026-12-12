import { computed, ref, watch } from 'vue'
import { DEFAULT_PAGE_SIZE } from './pagination'

/**
 * 前端内存分页。财付宝的列表接口都是「按 limit 取最近 N 条」，没有 pageNum/pageSize，
 * 所以分页在客户端做：source 是已加载的全量列表，rows 是当前页切片。
 * 口径对齐 HIS：默认 10 条/页，档位 10/20/50/100。
 */
export function usePager(source) {
  const page = ref(1)
  const size = ref(DEFAULT_PAGE_SIZE)
  const total = computed(() => source.value?.length || 0)
  const rows = computed(() => {
    const start = (page.value - 1) * size.value
    return (source.value || []).slice(start, start + size.value)
  })

  watch(size, () => {
    page.value = 1
  })

  // 列表被刷新变短时，页码要收回到最后一页，否则会停在空白页
  watch(total, () => {
    const max = Math.max(1, Math.ceil(total.value / size.value))
    if (page.value > max) page.value = max
  })

  return { page, size, total, rows }
}
