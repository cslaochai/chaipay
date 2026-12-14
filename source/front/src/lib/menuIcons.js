import { markRaw } from 'vue'
import {
  Aim, Calendar, ChatDotSquare, ChatLineSquare, Coin, Connection, DataLine, Document, DocumentAdd,
  DocumentChecked, Finished, Link, Lock, MapLocation, Message, Money, Notebook, Odometer, Operation,
  Promotion, RefreshLeft, Setting, Shop, Tickets, User, UserFilled, Wallet, WarningFilled
} from '@element-plus/icons-vue'

const ICONS = {
  Aim, Calendar, ChatDotSquare, ChatLineSquare, Coin, Connection, DataLine, Document, DocumentAdd,
  DocumentChecked, Finished, Link, Lock, MapLocation, Message, Money, Notebook, Odometer, Operation,
  Promotion, RefreshLeft, Setting, Shop, Tickets, User, UserFilled, Wallet, WarningFilled
}

export function iconOf(name) {
  return markRaw(ICONS[name] || Odometer)
}

/** 后端菜单树 → 侧栏结构；分组无子项时后端已过滤，这里只做图标映射 */
export function toGroups(menus) {
  return (menus || []).map(group => ({
    title: group.name,
    icon: iconOf(group.icon),
    items: (group.children || []).map(item => ({
      path: item.path,
      label: item.name,
      icon: iconOf(item.icon)
    }))
  }))
}
