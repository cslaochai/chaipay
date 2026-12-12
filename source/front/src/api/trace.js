import request from './request'

export default {
  /** 一笔单从受理到出款的七段轨迹 */
  detail: (intentNo) => request.get(`/trace/${intentNo}`)
}