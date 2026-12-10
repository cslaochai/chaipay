# -*- coding: utf-8 -*-
"""对 docs/01-初始化DDL 下全部建表脚本做静态校验（不连库）。"""
import glob
import os
import re
import sys

DDL_DIR = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))

# MySQL 8.0 保留字（只收录可能出现在本库列名里的子集，宁可多报不漏报）
RESERVED = {
    "accessible", "add", "all", "alter", "analyze", "and", "as", "asc", "before", "between",
    "bigint", "binary", "blob", "both", "by", "call", "cascade", "case", "change", "char",
    "character", "check", "collate", "column", "condition", "constraint", "continue",
    "convert", "create", "cross", "cube", "cume_dist", "current_date", "current_time",
    "current_timestamp", "current_user", "cursor", "database", "databases", "day_hour",
    "dec", "decimal", "declare", "default", "delayed", "delete", "dense_rank", "desc",
    "describe", "deterministic", "distinct", "distinctrow", "div", "double", "drop", "dual",
    "each", "else", "elseif", "empty", "enclosed", "escaped", "except", "exists", "exit",
    "explain", "false", "fetch", "first_value", "float", "for", "force", "foreign", "from",
    "fulltext", "function", "generated", "get", "grant", "group", "grouping", "groups",
    "having", "high_priority", "if", "ignore", "in", "index", "infile", "inner", "inout",
    "insensitive", "insert", "int", "integer", "interval", "into", "intersect", "is",
    "iterate", "join", "json_table", "key", "keys", "kill", "lag", "last_value", "lateral",
    "lead", "leading", "leave", "left", "like", "limit", "linear", "lines", "load",
    "localtime", "localtimestamp", "lock", "long", "longblob", "longtext", "loop",
    "low_priority", "match", "maxvalue", "mediumblob", "mediumint", "mediumtext", "middleint",
    "mod", "modifies", "natural", "no_write_to_binlog", "nth_value", "ntile", "null",
    "numeric", "of", "on", "optimize", "option", "optionally", "or", "order", "out", "outer",
    "outfile", "over", "partition", "percent_rank", "precision", "primary", "procedure",
    "purge", "range", "rank", "read", "reads", "read_write", "real", "recursive",
    "references", "regexp", "release", "rename", "repeat", "replace", "require", "restrict",
    "return", "revoke", "right", "rlike", "row", "rows", "row_number", "schema", "schemas",
    "second_microsecond", "select", "sensitive", "separator", "set", "show", "signal",
    "smallint", "spatial", "specific", "sql", "sqlexception", "sqlstate", "sqlwarning",
    "ssl", "starting", "stored", "straight_join", "system", "table", "terminated", "then",
    "tinyblob", "tinyint", "tinytext", "to", "trailing", "trigger", "true", "undo", "union",
    "unique", "unlock", "unsigned", "update", "usage", "use", "using", "utc_date", "utc_time",
    "utc_timestamp", "values", "varbinary", "varchar", "varcharacter", "varying", "virtual",
    "when", "where", "while", "window", "with", "write", "xor", "year_month", "zerofill",
}

errors = []
warnings = []
files = sorted(f for f in glob.glob(os.path.join(DDL_DIR, "*.sql"))
               if os.path.basename(f)[:2].isdigit()
               and not os.path.basename(f).startswith("00"))
total = 0
seen = {}

for path in files:
    base = os.path.basename(path)
    with open(path, "r", encoding="utf-8") as f:
        text = f.read()

    lines = text.splitlines()
    m = re.search(r"表数：(\d+)", lines[1] if len(lines) > 1 else "")
    declared = int(m.group(1)) if m else None
    stmts = re.findall(r"CREATE TABLE `([a-z0-9_]+)` \((.*?)\n\) ENGINE=InnoDB([^;]*);",
                       text, re.S)
    created = len(re.findall(r"CREATE TABLE `", text))
    total += created
    if declared != created:
        errors.append("%s 声明 %s 张，实际 %d 张" % (base, declared, created))
    if created != len(stmts):
        errors.append("%s 有 %d 张表语句不完整" % (base, created - len(stmts)))

    for tname, coldefs, tail in stmts:
        if tname in seen:
            errors.append("重复表名 %s（%s 与 %s）" % (tname, seen[tname], base))
        seen[tname] = base
        if not re.search(r"ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='[^']+'", ") ENGINE=InnoDB" + tail):
            errors.append("%s / %s 表尾参数不完整" % (base, tname))
        if coldefs.count("(") != coldefs.count(")"):
            errors.append("%s / %s 括号不配对" % (base, tname))
        rows = [l for l in coldefs.splitlines() if l.strip()]
        if rows[-1].rstrip().endswith(","):
            errors.append("%s / %s 末列多逗号" % (base, tname))
        cols = re.findall(r"^\s*`([A-Za-z0-9_]+)`\s+", coldefs, re.M)
        if not cols:
            errors.append("%s / %s 未解析到列" % (base, tname))
            continue
        if cols[0] != "id":
            errors.append("%s / %s 首列不是 id" % (base, tname))
        if "created_at" not in cols:
            # 第一批手写的 settlement_item / dispute 未建 created_at，属既有事实，只提示
            (warnings if base < "07" else errors).append("%s / %s 缺少 created_at" % (base, tname))
        dupc = sorted({c for c in cols if cols.count(c) > 1})
        if dupc:
            errors.append("%s / %s 重复列 %s" % (base, tname, ",".join(dupc)))
        for c in cols:
            if c.lower() in RESERVED:
                errors.append("%s / %s 列名是保留字 %s" % (base, tname, c))
            if len(c) > 64:
                errors.append("%s / %s 列名超长 %s" % (base, tname, c))
        if coldefs.count("'") % 2 != 0:
            errors.append("%s / %s 单引号未配对" % (base, tname))

if errors:
    print("发现 %d 处问题：" % len(errors))
    for e in errors:
        print("  " + e)
    sys.exit(1)

for w in warnings:
    print("提示：" + w)
print("扫描 %d 个脚本，%d 张表，全部通过静态校验。" % (len(files), total))