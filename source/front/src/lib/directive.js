import { hasPerm } from './auth'

/**
 * v-perm="'payment:operate'" 或 v-perm="['refund:create','payment:operate']"
 * 无权限直接把节点摘掉；后端还会再拦一次，前端隐藏只是少一次无效点击。
 */
export function setupPermission(app) {
  app.directive('perm', {
    mounted(el, binding) {
      if (!hasPerm(binding.value)) {
        el.parentNode?.removeChild(el)
      }
    }
  })
}
