# -*- coding: utf-8 -*-
"""336 张表在业务闭环上的落位，并校验每张表都有归属。

执行：python docs/01-初始化DDL/_generator/loop_map.py
输出的表数、覆盖情况会与 DDL 实际表名比对，多写、漏写、写错都会报出来。
"""

import glob
import os
import re
import sys

DDL_DIR = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))

# 段编码、段名、这一段的职责、表清单
STAGES = [
    ("L1", "平台底座", "权限、字典、号段、任务、告警、工单、参数、审计，被所有段引用", [
        "sys_dict", "sys_dict_item", "sys_user", "sys_role", "sys_user_role",
        "sys_permission", "sys_role_permission", "sys_menu", "sys_login_log",
        "sys_operation_log", "sys_notice", "sys_attachment", "sys_job", "sys_job_log",
        "sys_sequence", "ops_alert", "ops_alert_ack", "ops_change_record",
        "support_ticket", "ticket_message", "ticket_sla", "platform_announcement",
        "sys_param", "audit_log",
    ]),
    ("L2", "商户准入", "进件、尽调、签约、代理与 ISV 挂靠，产出 merchant_no 与费率方案", [
        "merchant", "merchant_apply", "merchant_document", "merchant_settle_account",
        "merchant_ext", "merchant_contact", "merchant_address", "merchant_business",
        "merchant_shareholder", "merchant_bank_verify", "merchant_apply_step",
        "merchant_apply_supplement", "merchant_apply_audit", "merchant_document_ocr",
        "merchant_document_verify", "merchant_contract", "merchant_contract_annex",
        "merchant_store", "merchant_terminal", "merchant_terminal_bind",
        "merchant_tag", "merchant_tag_rel", "merchant_group", "merchant_group_rel",
        "merchant_status_log", "merchant_freeze", "merchant_settle_plan",
        "merchant_risk_profile", "kyc_case", "kyc_beneficiary", "kyc_document",
        "kyc_questionnaire", "kyc_screening", "kyc_review_log", "ubo_verify",
        "agent", "agent_level", "agent_rel", "agent_merchant_rel", "agent_apply",
        "isv_app", "isv_auth", "isv_merchant_rel",
    ]),
    ("L3", "产品定价与通道配置", "卖什么、多贵、走哪条通道、按什么对账，是后续每一段的判断依据", [
        "pay_product", "pay_product_channel", "pay_scene", "pay_method",
        "pay_method_limit", "merchant_rate_change", "merchant_rate_quote",
        "merchant_product_limit", "merchant_limit_usage", "merchant_rate_plan",
        "merchant_rate_item", "merchant_product", "channel_account", "channel_credential",
        "fee_rule", "fee_rule_tier", "channel", "currency", "fx_rate_history", "dcc_rule",
        "apm_provider", "apm_method", "apm_country_rule", "interchange_rate",
        "scheme_fee_schedule", "iso8583_field_dict", "chargeback_reason_code",
        "account_subject", "subject_mapping", "journal_template", "journal_template_line",
        "bank", "bank_branch", "bank_account", "payout_channel", "payout_channel_config",
        "payout_route", "settlement_calendar", "settlement_cycle_config", "currency_pair",
        "corridor", "corridor_rule", "agent_commission_rule", "isv_commission",
        "recon_rule", "recon_mismatch_type", "channel_recon_config", "file_template",
        "file_parse_rule", "risk_rule", "risk_rule_condition", "risk_rule_action",
        "risk_rule_version", "risk_model", "risk_feature", "risk_model_feature",
        "velocity_rule", "aml_rule", "sanction_source",
    ]),
    ("L4", "交易受理", "下单、幂等、拆单、场景数据，产出 intent_no 与 attempt_no", [
        "payment_intent", "payment_attempt", "idempotency_record", "trade_item",
        "trade_amount", "trade_split", "trade_status_log", "trade_attach", "trade_ext",
        "chaipay_trade", "card_token", "three_ds_verification", "apm_redirect",
        "wallet_payment", "wallet_binding", "upi_collect",
    ]),
    ("L5", "授权与请款", "报文往返、冻结额度、请款、撤销、预授权、订阅扣款，产出 auth_no 与 capture_no", [
        "auth_request", "auth_result", "auth_hold", "capture", "capture_item",
        "void_record", "preauth", "preauth_settle", "preauth_release", "agreement",
        "agreement_plan", "deduct_task", "pix_charge", "pix_return", "sepa_mandate",
        "sepa_collection", "sepa_return", "ach_mandate", "ach_batch", "ach_entry",
        "boleto_charge", "konbini_charge", "scheme_message", "scheme_message_field",
        "scheme_message_log",
    ]),
    ("L6", "风控与合规执行", "每笔必过的评分、名单、频次、反洗钱，产出 risk_score 与 alert", [
        "risk_event", "risk_list", "risk_list_hit", "risk_case", "aml_report",
        "risk_score", "risk_score_detail", "device_fingerprint", "ip_reputation",
        "velocity_counter", "risk_case_action", "risk_case_evidence", "chargeback_alert",
        "sanction_screen", "sanction_match", "pep_check", "aml_alert", "aml_case",
    ]),
    ("L7", "计费与记账", "把每一笔单翻译成费用与分录，产出 voucher_no 与 ledger_entry", [
        "pricing_snapshot", "fee_detail", "fee_bill", "ledger_account", "ledger_entry",
        "outbox_event", "voucher", "accounting_period", "account_balance_daily",
        "adjustment", "voucher_line", "trial_balance", "trial_balance_item",
        "accounting_close_task", "posting_error_log", "fx_gain_loss",
    ]),
    ("L8", "退款拒付与争议", "反向单据与举证，产出 refund_no 与 dispute_no", [
        "refund", "refund_item", "refund_fee_return", "chaipay_refund",
        "chaipay_notify_task", "dispute", "chargeback_lifecycle", "chargeback_document",
        "representment", "retrieval_request", "arbitration",
    ]),
    ("L9", "清分与结算", "通道清分、可结算余额、暂扣与保证金、分账，产出 settlement_no", [
        "settlement_batch", "settlement_item", "clearing_file", "clearing_item",
        "payout_schedule", "clearing_batch", "clearing_summary", "clearing_reject",
        "settlement_report", "settlement_report_item", "merchant_balance",
        "merchant_in_transit", "merchant_pending_settle", "account_statement",
        "account_balance_snapshot", "account_limit", "account_limit_usage",
        "account_freeze", "account_freeze_detail", "reserve_account", "reserve_release",
        "account_reconcile", "clearing_task", "settlement_hold", "settlement_release",
        "settlement_statement", "settlement_statement_item", "payout_fee",
        "profit_sharing_order", "profit_sharing_receiver", "profit_sharing_detail",
        "profit_sharing_return", "profit_sharing_rule",
    ]),
    ("L10", "出款与资金", "把钱真的付出去，产出 payout_no 与 bank_receipt", [
        "settlement_payout", "payout_item", "bank_receipt", "payout_batch",
        "payout_batch_item", "payout_approval", "payout_notify", "bank_return",
        "bank_return_item", "pay_account", "pay_account_txn", "pay_recharge_order",
        "pay_withdraw_order", "fund_account", "fund_transfer", "bank_statement",
        "bank_statement_item", "wallet", "wallet_txn", "wallet_topup", "sub_account",
        "sub_account_txn", "sub_account_settle", "virtual_account",
        "virtual_account_assign", "virtual_account_receipt", "fund_sub_account",
        "fund_position", "position_snapshot", "fund_freeze", "cash_flow",
        "interest_accrual", "agent_commission", "agent_wallet", "agent_wallet_txn",
        "agent_settle",
    ]),
    ("L11", "对账与差错", "三方对账、账实核对、差异闭环，产出 recon_no 与 case_no", [
        "recon_record", "recon_batch", "recon_file", "recon_item", "recon_diff",
        "recon_case", "recon_task", "recon_summary", "file_parse_log", "ledger_recon",
        "internal_recon", "recon_report", "diff_adjust_rel", "recon_case_reply",
        "bank_recon_diff",
    ]),
    ("L12", "外汇与申报", "锁汇、换汇、头寸、涉外申报与清关，产出 declaration_no", [
        "fx_quote", "fx_deal", "declaration", "trade_doc", "fx_quote_request",
        "fx_quote_usage", "fx_deal_allocation", "fx_position", "fx_hedge",
        "dcc_transaction", "declaration_item", "declaration_batch",
        "declaration_correction", "customs_declaration",
    ]),
    ("L13", "报表与运营", "日汇总、指标、报表、账单文件，是闭环的出口", [
        "bill_file", "report_template", "report_instance", "report_snapshot",
        "metric_def", "metric_value", "stat_trade_daily", "stat_merchant_daily",
        "stat_channel_daily", "dashboard", "dashboard_widget",
    ]),
    ("L14", "开放平台治理", "应用、密钥、权限点、配额、回调投递、沙箱，是闭环的入口闸门", [
        "open_app", "open_app_key", "api_call_log", "open_webhook_endpoint",
        "open_webhook_delivery", "open_api_scope", "open_app_scope", "open_api_quota",
        "open_api_quota_usage", "open_oauth_client", "open_oauth_token",
        "open_api_error_code", "open_sdk_version", "open_doc_version",
        "open_sandbox_record",
    ]),
]


def ddl_tables():
    names = []
    for path in sorted(glob.glob(os.path.join(DDL_DIR, "*.sql"))):
        base = os.path.basename(path)
        if not base[:2].isdigit() or base.startswith("00"):
            continue
        with open(path, "r", encoding="utf-8") as f:
            names.extend(re.findall(r"CREATE TABLE `([a-z0-9_]+)`", f.read()))
    return names


def main():
    actual = ddl_tables()
    assigned = []
    problems = []

    for code, name, duty, tables in STAGES:
        for t in tables:
            if assigned.count(t) == 1:
                problems.append("表 %s 被重复分配" % t)
            assigned.append(t)
        print("%s %-14s %3d 张  %s" % (code, name, len(tables), duty))

    missing = [t for t in actual if t not in assigned]
    unknown = [t for t in assigned if t not in actual]

    print("-" * 60)
    print("DDL 实际 %d 张，闭环分配 %d 张，段数 %d" % (len(actual), len(set(assigned)), len(STAGES)))
    if missing:
        print("未落位的表 %d 张：%s" % (len(missing), ", ".join(missing)))
    if unknown:
        print("映射里写了但库里没有的表 %d 张：%s" % (len(unknown), ", ".join(unknown)))
    for p in problems:
        print(p)
    if missing or unknown or problems:
        return 1
    print("全部表都有归属，无重复、无孤岛。")
    return 0


if __name__ == "__main__":
    sys.exit(main())