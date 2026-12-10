# -*- coding: utf-8 -*-
"""生成 chaipay 商户铺底数据：1500 家，覆盖流向地图上的 38 个国家/地区。
产出：
  1) seed/merchants.csv（后端 SeedData 读取，唯一数据源）
  2) docs/02-铺底基础数据/02-商户铺底.sql（手工初始化/老库对齐）
随机种子固定，重跑结果一致；要改商户画像只调这里的国家权重、业态池和费率基准。
"""
import csv
import random
from datetime import datetime, timedelta
from pathlib import Path

random.seed(20261210)

ROOT = Path(r"E:\work_source\his_cslk\chaipay")
CSV_PATH = ROOT / "source/back_end/chaipay-ms-platform/src/main/resources/seed/merchants.csv"
SQL_PATH = ROOT / "docs/02-铺底基础数据/02-商户铺底.sql"

# 国家 -> (中文名, 结算币种, 城市池, 权重)
COUNTRIES = {
    "US": ("美国", "USD", ["纽约", "洛杉矶", "旧金山", "西雅图", "芝加哥", "休斯顿", "波士顿", "达拉斯"], 180),
    "CN": ("中国", "CNY", ["上海", "深圳", "广州", "杭州", "宁波", "厦门", "青岛", "成都", "苏州", "义乌"], 150),
    "SG": ("新加坡", "SGD", ["新加坡", "裕廊", "乌节", "加东", "圣淘沙"], 90),
    "HK": ("中国香港", "HKD", ["中环", "铜锣湾", "尖沙咀", "旺角", "观塘", "荃湾"], 80),
    "JP": ("日本", "JPY", ["东京", "大阪", "名古屋", "福冈", "札幌", "横滨", "京都"], 90),
    "GB": ("英国", "GBP", ["伦敦", "曼彻斯特", "伯明翰", "爱丁堡", "格拉斯哥", "布里斯托"], 90),
    "DE": ("德国", "EUR", ["慕尼黑", "汉堡", "法兰克福", "科隆", "斯图加特", "杜塞尔多夫"], 80),
    "FR": ("法国", "EUR", ["巴黎", "里昂", "马赛", "里尔", "波尔多", "图卢兹"], 60),
    "KR": ("韩国", "KRW", ["首尔", "釜山", "仁川", "大邱", "光州"], 55),
    "AU": ("澳大利亚", "AUD", ["悉尼", "墨尔本", "布里斯班", "珀斯", "阿德莱德"], 50),
    "CA": ("加拿大", "CAD", ["多伦多", "温哥华", "蒙特利尔", "卡尔加里", "渥太华"], 45),
    "BR": ("巴西", "BRL", ["圣保罗", "里约热内卢", "库里蒂巴", "贝洛奥里藏特"], 45),
    "NL": ("荷兰", "EUR", ["阿姆斯特丹", "鹿特丹", "海牙", "乌得勒支"], 45),
    "IN": ("印度", "INR", ["孟买", "班加罗尔", "德里", "金奈", "海得拉巴", "浦那"], 40),
    "TH": ("泰国", "THB", ["曼谷", "清迈", "普吉", "芭提雅", "孔敬"], 40),
    "MY": ("马来西亚", "MYR", ["吉隆坡", "槟城", "新山", "古晋"], 40),
    "ID": ("印度尼西亚", "IDR", ["雅加达", "泗水", "万隆", "登巴萨", "棉兰"], 40),
    "ES": ("西班牙", "EUR", ["马德里", "巴塞罗那", "瓦伦西亚", "塞维利亚"], 40),
    "IT": ("意大利", "EUR", ["米兰", "罗马", "都灵", "佛罗伦萨", "那不勒斯"], 40),
    "PH": ("菲律宾", "PHP", ["马尼拉", "宿务", "达沃", "奎松"], 35),
    "VN": ("越南", "VND", ["胡志明市", "河内", "岘港", "海防"], 35),
    "AE": ("阿联酋", "AED", ["迪拜", "阿布扎比", "沙迦"], 30),
    "MX": ("墨西哥", "MXN", ["墨西哥城", "蒙特雷", "瓜达拉哈拉", "蒂华纳"], 25),
    "TW": ("中国台湾", "TWD", ["台北", "台中", "高雄", "新竹"], 20),
    "PT": ("葡萄牙", "EUR", ["里斯本", "波尔图", "布拉加"], 15),
    "BE": ("比利时", "EUR", ["布鲁塞尔", "安特卫普", "根特"], 15),
    "IE": ("爱尔兰", "EUR", ["都柏林", "科克", "高威"], 15),
    "SA": ("沙特阿拉伯", "SAR", ["利雅得", "吉达", "达曼"], 15),
    "ZA": ("南非", "ZAR", ["约翰内斯堡", "开普敦", "德班"], 12),
    "TR": ("土耳其", "TRY", ["伊斯坦布尔", "安卡拉", "伊兹密尔"], 12),
    "SE": ("瑞典", "SEK", ["斯德哥尔摩", "哥德堡", "马尔默"], 12),
    "PL": ("波兰", "PLN", ["华沙", "克拉科夫", "格但斯克"], 12),
    "AT": ("奥地利", "EUR", ["维也纳", "萨尔茨堡", "格拉茨"], 12),
    "CH": ("瑞士", "CHF", ["苏黎世", "日内瓦", "巴塞尔"], 10),
    "FI": ("芬兰", "EUR", ["赫尔辛基", "坦佩雷", "图尔库"], 10),
    "DK": ("丹麦", "DKK", ["哥本哈根", "奥胡斯"], 8),
    "NO": ("挪威", "NOK", ["奥斯陆", "卑尔根"], 8),
    "GR": ("希腊", "EUR", ["雅典", "塞萨洛尼基", "比雷埃夫斯"], 8),
}

BRANDS = ["极光", "星野", "千帆", "长河", "山海", "青禾", "晨光", "白鹭", "春江", "琥珀",
          "远山", "北岸", "半岛", "微光", "拾光", "云帆", "九章", "沐光", "一格", "三川",
          "木石", "溪川", "望海", "栖木", "澜山", "墨白", "乔木", "晴川", "沙洲", "松间",
          "棠下", "天青", "万物", "小满", "新叶", "云上", "知行", "竹里", "初白", "流苏"]

# 业态：名称（商户名里用的口语叫法）, MCC, 基准费率 bps
INDUSTRIES = [
    ("综合零售", "5999", 240), ("生鲜超市", "5411", 250), ("服饰", "5651", 260),
    ("鞋履", "5661", 255), ("百货商店", "5311", 235), ("数码", "5732", 230),
    ("数字商品", "5734", 195), ("家电", "5722", 210), ("药房", "5912", 270),
    ("美妆", "5977", 265), ("珠宝钟表", "5944", 285), ("户外装备", "5941", 245),
    ("图书文具", "5942", 250), ("花艺", "5992", 260), ("宠物用品", "5995", 255),
    ("酒店", "7011", 225), ("餐饮", "5812", 265), ("快餐", "5814", 245),
    ("旅行社", "4722", 285), ("培训中心", "8299", 300), ("门诊部", "8011", 310),
    ("健身中心", "7997", 255), ("传媒", "7311", 230), ("软件科技", "7372", 190),
    ("数字传媒", "5815", 225), ("家居", "5712", 250), ("工业配件", "5085", 235),
    ("信息技术", "5045", 215), ("通信服务", "4814", 240), ("出行服务", "4121", 245),
]

# 固定手续费（最小单位），按币种
FIXED_FEE = {
    "USD": 30, "EUR": 25, "GBP": 20, "HKD": 200, "SGD": 60, "CNY": 200, "JPY": 50,
    "KRW": 400, "THB": 1000, "MYR": 150, "IDR": 5000, "PHP": 1500, "VND": 5000,
    "AED": 100, "AUD": 30, "CAD": 35, "BRL": 0, "INR": 2500, "MXN": 500, "ZAR": 500,
    "TRY": 500, "SEK": 300, "PLN": 100, "DKK": 200, "NOK": 300, "CHF": 30, "SAR": 100, "TWD": 1000,
}

# 已存在的 25 家（保持商户号、名称、费率、状态、进件时间不动，顺序与库内 id 1~25 一致）
EXISTING = [
    ("MERUS0001", "极光环球百货（美国）", "US", "USD", "5999", 250, 0, "NORMAL", "ACTIVE", "2026-01-08 10:12:00"),
    ("MERSG0001", "海峡数码（新加坡）", "SG", "SGD", "5732", 280, 200, "NORMAL", "ACTIVE", "2026-01-15 14:36:00"),
    ("MERCN0001", "长江出口贸易（中国）", "CN", "CNY", "5045", 220, 0, "NORMAL", "ACTIVE", "2026-02-03 09:48:00"),
    ("MERUS0002", "落基山户外装备（美国）", "US", "USD", "5941", 240, 25, "NORMAL", "ACTIVE", "2026-02-19 11:05:00"),
    ("MERUS0003", "湾区云服务（美国）", "US", "USD", "5734", 190, 30, "LOW", "ACTIVE", "2026-03-02 16:22:00"),
    ("MERGB0001", "伦敦买手集合店（英国）", "GB", "GBP", "5691", 300, 20, "NORMAL", "ACTIVE", "2026-03-11 10:41:00"),
    ("MERDE0001", "莱茵工业配件（德国）", "DE", "EUR", "5085", 235, 25, "NORMAL", "ACTIVE", "2026-03-24 13:17:00"),
    ("MERDE0002", "柏林数字内容（德国）", "DE", "EUR", "5734", 210, 0, "HIGH", "SUSPENDED", "2026-04-07 09:33:00"),
    ("MERFR0001", "巴黎美妆集合（法国）", "FR", "EUR", "5977", 265, 25, "NORMAL", "ACTIVE", "2026-04-21 15:09:00"),
    ("MERHK0001", "维港跨境药房（中国香港）", "HK", "HKD", "5912", 275, 200, "NORMAL", "ACTIVE", "2026-05-06 10:58:00"),
    ("MERJP0001", "东京家电量贩（日本）", "JP", "JPY", "5722", 205, 30, "LOW", "ACTIVE", "2026-05-18 14:04:00"),
    ("MERJP0002", "大阪医疗美容（日本）", "JP", "JPY", "8011", 320, 0, "LOW", "ACTIVE", "2026-05-29 09:26:00"),
    ("MERKR0001", "首尔潮流服饰（韩国）", "KR", "KRW", "5651", 255, 0, "NORMAL", "ACTIVE", "2026-06-08 11:47:00"),
    ("MERMY0001", "吉隆坡生鲜超市（马来西亚）", "MY", "MYR", "5411", 260, 100, "NORMAL", "ACTIVE", "2026-06-19 08:52:00"),
    ("MERTH0001", "曼谷旅行服务（泰国）", "TH", "THB", "4722", 290, 0, "HIGH", "SUSPENDED", "2026-07-01 17:30:00"),
    ("MERID0001", "雅加达出行平台（印度尼西亚）", "ID", "IDR", "4121", 245, 2000, "NORMAL", "ACTIVE", "2026-07-14 10:19:00"),
    ("MERPH0001", "马尼拉在线教育（菲律宾）", "PH", "PHP", "8299", 305, 0, "NORMAL", "ACTIVE", "2026-07-27 13:55:00"),
    ("MERVN0001", "西贡家居出口（越南）", "VN", "VND", "5712", 275, 0, "NORMAL", "ACTIVE", "2026-08-05 09:07:00"),
    ("MERAE0001", "迪拜免税零售（阿联酋）", "AE", "AED", "5311", 195, 100, "LOW", "ACTIVE", "2026-08-18 16:41:00"),
    ("MERAU0001", "悉尼户外用品（澳大利亚）", "AU", "AUD", "5941", 250, 30, "NORMAL", "ACTIVE", "2026-09-02 10:33:00"),
    ("MERBR0001", "圣保罗跨境直邮（巴西）", "BR", "BRL", "5999", 310, 0, "HIGH", "SUSPENDED", "2026-09-16 15:12:00"),
    ("MERCA0001", "多伦多数字广告（加拿大）", "CA", "CAD", "7311", 225, 0, "NORMAL", "CLOSED", "2026-09-28 11:24:00"),
    ("MERSG0002", "狮城支付科技（新加坡）", "SG", "SGD", "7372", 185, 25, "LOW", "ACTIVE", "2026-10-15 09:50:00"),
    ("MERUS0004", "纽约数字媒体（美国）", "US", "USD", "5815", 230, 25, "NORMAL", "CLOSED", "2026-11-03 14:28:00"),
    ("MERGB0002", "曼彻斯特娱乐城（英国）", "GB", "GBP", "7995", 350, 20, "HIGH", "SUSPENDED", "2026-11-21 10:02:00"),
]

TOTAL = 2000
BASE_TOTAL = 1500  # 第一批 1500 家的生成结果保持不变，第二批 500 家追加在后面


def pick_status():
    r = random.random()
    if r < 0.88:
        return "ACTIVE"
    if r < 0.96:
        return "SUSPENDED"
    return "CLOSED"


def pick_risk():
    r = random.random()
    if r < 0.70:
        return "NORMAL"
    if r < 0.92:
        return "LOW"
    return "HIGH"


def pick_time():
    start = datetime(2024, 6, 1)
    end = datetime(2026, 12, 9)
    span = (end - start).days
    # 平方分布，越近越多，像真实进件曲线
    day = int(span * (random.random() ** 1.8))
    moment = start + timedelta(days=day,
                               hours=random.randint(8, 21),
                               minutes=random.randint(0, 59),
                               seconds=random.randint(0, 59))
    return moment.strftime("%Y-%m-%d %H:%M:%S")


def allocate(total):
    """按权重把 total 家分到国家，保证总数精确"""
    weight_sum = sum(w for _, _, _, w in COUNTRIES.values())
    counts = {c: max(1, round(w / weight_sum * total)) for c, (_, _, _, w) in COUNTRIES.items()}
    diff = total - sum(counts.values())
    order = sorted(counts, key=lambda c: counts[c], reverse=True)
    i = 0
    while diff != 0:
        c = order[i % len(order)]
        if diff > 0:
            counts[c] += 1
            diff -= 1
        elif counts[c] > 1:
            counts[c] -= 1
            diff += 1
        i += 1
    return counts


def build():
    rows = [list(r) for r in EXISTING]
    used_names = {r[1] for r in rows}
    used_nos = {r[0] for r in rows}
    seq = {}
    for r in rows:
        seq[r[2]] = max(seq.get(r[2], 0), int(r[0][-4:]))

    counts = allocate(BASE_TOTAL)
    for country, (cn_name, currency, cities, _) in COUNTRIES.items():
        need = counts[country] - sum(1 for r in rows if r[2] == country)
        for _ in range(max(0, need)):
            while True:
                city = random.choice(cities)
                brand = random.choice(BRANDS)
                industry, mcc, base_bps = random.choice(INDUSTRIES)
                name = f"{city}{brand}{industry}（{cn_name}）"
                if name not in used_names:
                    used_names.add(name)
                    break
            seq[country] = seq.get(country, 0) + 1
            no = f"MER{country}{seq[country]:04d}"
            while no in used_nos:
                seq[country] += 1
                no = f"MER{country}{seq[country]:04d}"
            used_nos.add(no)
            bps = base_bps + random.randint(-25, 45)
            bps = max(150, min(380, int(round(bps / 5.0) * 5)))
            fixed = 0 if random.random() < 0.12 else FIXED_FEE.get(currency, 0)
            rows.append([no, name, country, currency, mcc, bps, fixed,
                         pick_risk(), pick_status(), pick_time()])

    # 第二批：再补 500 家。换一个随机种子，只往后追加，已有商户的号与名称一个都不动。
    random.seed(20261211)
    extra_total = TOTAL - BASE_TOTAL
    extra_counts = allocate(extra_total)
    for country, (cn_name, currency, cities, _) in COUNTRIES.items():
        for _ in range(extra_counts[country]):
            while True:
                city = random.choice(cities)
                brand = random.choice(BRANDS)
                industry, mcc, base_bps = random.choice(INDUSTRIES)
                name = f"{city}{brand}{industry}分店（{cn_name}）"
                if name not in used_names:
                    used_names.add(name)
                    break
            seq[country] = seq.get(country, 0) + 1
            no = f"MER{country}{seq[country]:04d}"
            while no in used_nos:
                seq[country] += 1
                no = f"MER{country}{seq[country]:04d}"
            used_nos.add(no)
            bps = base_bps + random.randint(-25, 45)
            bps = max(150, min(380, int(round(bps / 5.0) * 5)))
            fixed = 0 if random.random() < 0.12 else FIXED_FEE.get(currency, 0)
            rows.append([no, name, country, currency, mcc, bps, fixed,
                         pick_risk(), pick_status(), pick_time()])

    rows[25:] = sorted(rows[25:], key=lambda r: r[9])  # 后补的按进件时间排序，列表倒序看起来自然
    return rows


def write_csv(rows):
    CSV_PATH.parent.mkdir(parents=True, exist_ok=True)
    with CSV_PATH.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["merchant_no", "name", "country", "currency", "mcc",
                    "fee_rate_bps", "fixed_fee_minor", "risk_level", "status", "created_at"])
        w.writerows(rows)


def write_sql(rows):
    head = (f"-- 铺底商户数据：{len(rows)} 家，覆盖流向地图上 38 个国家/地区\n"
            "-- 库：chaipay    说明：本文件由 seed/merchants.csv 生成，两者内容一致；"
            "空库启动时 SeedData 也会读同一份 CSV 补铺，这份脚本用于手工初始化或老库对齐。\n"
            "-- 费率口径：交易手续费率按行业基准 ± 抖动（1.50%~3.80%），固定手续费按结算币种最小单位。\n\n"
            "USE `chaipay`;\n\n"
            "INSERT INTO `merchant` (`id`, `merchant_no`, `name`, `country`, `settlement_currency`, "
            "`fee_rate_bps`, `fixed_fee_minor`, `mcc`, `risk_level`, `status`, `created_at`) VALUES\n")
    lines = []
    for i, r in enumerate(rows, start=1):
        no, name, country, cur, mcc, bps, fixed, risk, status, created = r
        comma = "," if i < len(rows) else ";"
        lines.append(f"({i}, '{no}', '{name}', '{country}', '{cur}', {bps}, {fixed}, '{mcc}', "
                     f"'{risk}', '{status}', '{created}'){comma}")
    SQL_PATH.write_text(head + "\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    data = build()
    assert len(data) == TOTAL, len(data)
    write_csv(data)
    write_sql(data)
    print("rows:", len(data), "countries:", len({r[2] for r in data}))
