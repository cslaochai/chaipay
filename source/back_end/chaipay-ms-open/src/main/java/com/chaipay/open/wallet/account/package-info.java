/**
 * 财付宝钱包 · 账户：开户、余额、冻结解冻、扣款、充值、提现、账户对账。
 *
 * <p>全部是运营台接口，挂 /api/chaipay/**，JWT + 权限点：普通操作 account:operate，
 * 冻结解冻单独 account:freeze。
 *
 * <p>余额变动一律走 {@code AccountService} / {@code AccountLedger} 记账，不直接改余额字段；
 * 表：pay_account / pay_account_txn / pay_recharge_order / pay_withdraw_order。
 */
package com.chaipay.open.wallet.account;
