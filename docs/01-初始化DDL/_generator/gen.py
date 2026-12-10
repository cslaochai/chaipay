#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
把 _generator/spec_*.py 里的表规格生成为 docs/01-初始化DDL 下的建表脚本与全库表目录。

规格格式：
    (表名, 中文名, 一句话用途, [
        (列名, 类型别名, 注释, 标记),
        ...
    ])

类型别名：i=int  b=tinyint  m=bigint(金额分)  d=decimal(18,6)  t=datetime(6)
          dt=date  tx=text  j=longtext  s8/s16/s32/s40/s60/s80/s120/s200/s300/s400/s500=varchar(N)
标记：U=唯一索引  I=普通索引  ?=可空（默认 NOT NULL），可组合写 "U"、"I?"、"?"

每次改完规格执行：python docs/01-初始化DDL/_generator/gen.py
"""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.dirname(HERE)
DOC_OUT = os.path.normpath(os.path.join(OUT_DIR, "..", "00-设计文档", "08-全库表目录.md"))

sys.path.insert(0, HERE)

import spec_a  # noqa: E402
import spec_b  # noqa: E402
import spec_c  # noqa: E402
import spec_d  # noqa: E402
import spec_e  # noqa: E402

GROUPS = spec_a.GROUPS + spec_b.GROUPS + spec_c.GROUPS + spec_d.GROUPS + spec_e.GROUPS

SIMPLE_TYPES = {
    "i": "int",
    "b": "tinyint",
    "m": "bigint",
    "d": "decimal(18,6)",
    "t": "datetime(6)",
    "dt": "date",
    "tx": "text",
    "j": "longtext",
}


def sql_type(alias):
    if alias in SIMPLE_TYPES:
        return SIMPLE_TYPES[alias]
    if alias.startswith("s") and alias[1:].isdigit():
        return "varchar(%s)" % alias[1:]
    raise ValueError("未知类型别名: %s" % alias)


def render_table(name, cn, desc, cols):
    lines = []
    lines.append("-- ----------------------------")
    lines.append("-- %s  %s  %s" % (name, cn, desc))
    lines.append("-- ----------------------------")
    lines.append("CREATE TABLE `%s` (" % name)
    lines.append("  `id` bigint NOT NULL COMMENT '主键（雪花ID）',")
    for col, typ, comment, flags in cols:
        null_sql = "DEFAULT NULL" if "?" in flags else "NOT NULL"
        lines.append("  `%s` %s %s COMMENT '%s'," % (col, sql_type(typ), null_sql, comment))
    lines.append("  `created_at` datetime(6) NOT NULL COMMENT '创建时间',")
    lines.append("  PRIMARY KEY (`id`),")
    keys = []
    for col, typ, comment, flags in cols:
        if "U" in flags:
            keys.append("  UNIQUE KEY `uk_%s_%s` (`%s`)" % (name, col, col))
        elif "I" in flags:
            keys.append("  KEY `idx_%s_%s` (`%s`)" % (name, col, col))
    for i, k in enumerate(keys):
        lines.append(k + ("," if i < len(keys) - 1 else ""))
    lines.append(") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='%s';" % cn)
    return "\n".join(lines)


def main():
    all_tables = []
    doc_rows = []

    for group in GROUPS:
        fname, domain, desc, tables = group["file"], group["domain"], group["desc"], group["tables"]
        chunks = ["-- 领域：%s（%s）" % (fname, domain),
                  "-- 库：chaipay    表数：%d" % len(tables),
                  "-- 说明：%s" % desc,
                  ""]
        for name, cn, tdesc, cols in tables:
            chunks.append(render_table(name, cn, tdesc, cols))
            chunks.append("")
            all_tables.append((fname, name, cn, tdesc))
        path = os.path.join(OUT_DIR, fname + ".sql")
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(chunks).rstrip() + "\n")
        doc_rows.append((fname, domain, len(tables)))
        print("%-28s %3d 张" % (fname, len(tables)))

    names = [t[1] for t in all_tables]
    dup = sorted({n for n in names if names.count(n) > 1})
    if dup:
        print("重复表名: %s" % ", ".join(dup))
        return 1

    # 生成全库表目录
    md = []
    md.append("# 全库表目录\n")
    md.append("全库 **%d 张表**，分三批建成：第一批 22 张（`01`~`06`，收单主链路）、第二批 53 张（`07`~`14`，机构化运营）、第三批 %d 张（`20`~`34`，产品线与支撑域）。\n"
              % (len(all_tables) + 75, len(all_tables)))
    md.append("第三批按「一条业务线一张到十几张表」铺开：产品线（收单/分账/代付/钱包/订阅）、各市场本地支付方式、卡组织报文与拒付生命周期、商户与代理体系、账户与钱包、会计与资金、清结算与出款、对账、风控、合规申报、外汇走廊、开放平台、运营支撑、数据报表。\n")
    md.append("| 脚本 | 领域 | 表数 |")
    md.append("|---|---|---|")
    for fname, domain, n in doc_rows:
        md.append("| `%s` | %s | %d |" % (fname, domain, n))
    md.append("")
    cur = None
    for fname, name, cn, tdesc in all_tables:
        if fname != cur:
            md.append("\n## %s\n" % fname)
            md.append("| 表 | 名称 | 用途 |")
            md.append("|---|---|---|")
            cur = fname
        md.append("| `%s` | %s | %s |" % (name, cn, tdesc))
    with open(DOC_OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(md) + "\n")

    print("-" * 40)
    print("第三批合计 %d 张，全库 %d 张" % (len(all_tables), len(all_tables) + 75))
    print("目录已写入 %s" % DOC_OUT)
    return 0


if __name__ == "__main__":
    sys.exit(main())