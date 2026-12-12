/**
 * 商户中心菜单：写死在前端。
 *
 * <p>商户端只有这五个页面，也不按角色裁剪——一个商户一个账号，进来就能用全部功能，
 * 没必要为每家商户在 sys_menu / sys_role 里维护一份同样的菜单。运营台仍然走库里的菜单，
 * 两边不共用这套清单。
 *
 * <p>结构沿用后端下发时的形状（name / icon / children），toGroups 与 App.vue 都不用改。
 * 图标名取 @element-plus/icons-vue 里的组件名，写错会退化成默认图标而不是报错。
 */
export const MCH_MENUS = [
  {
    name: '商户中心',
    icon: 'Shop',
    children: [
      { name: '账户总览', path: '/mch/dashboard', icon: 'Odometer' },
      { name: '交易与退款', path: '/mch/payments', icon: 'Tickets' },
      { name: '对账与账单', path: '/mch/bills', icon: 'DocumentChecked' },
      { name: '账户与结算', path: '/mch/accounts', icon: 'Wallet' },
      { name: '拒付与争议', path: '/mch/disputes', icon: 'WarningFilled' }
    ]
  }
]