# 财付宝 · 商户中心（merchant-front）

商户自助控制台，独立站点。运营台（`../front`，5176）只服务平台岗位，本站只服务商户主体，
两个前端共用一个后端（`chaipay-web`，8099），靠账号的 `subjectType=MERCHANT` 与 `mch:**` 权限隔离。

## 跑起来

```bash
# 1) 后端
java -jar ../back_end/chaipay-web/target/chaipay-web-1.0.0.jar

# 2) 商户中心（本目录）
npm install
npm run dev          # http://localhost:5177

# 3) 运营台（可选，另开一个终端）
cd ../front && npm run dev   # http://localhost:5176
```

## 约定

- 路由与菜单：路径沿用后端 `sys_menu` 下发的 `/mch/*`，不再做二次映射。
- 登录：只接受商户账号；平台账号登录会被拒绝并提示去运营台。演示口令统一 `admin123`。
- 接口：全部走 `/api/mch/**`，服务端按 `MchContext` 取当前商户，前端拼不了别人的商户号。
- 页面：账户总览 / 交易与退款 / 对账与账单 / 账户与结算（含结算设置、子账号、开发者事件日志）/ 拒付与争议。

## 已规划未做

收款工具（支付链接、收款码、收银台跳转）、客户与支付方式、测试/正式密钥、KYC 与合规资料、
发票与通知偏好、换汇记录。按此顺序补，先保证每块都有真实的读写与空态。