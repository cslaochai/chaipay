# -*- coding: utf-8 -*-
"""
商户铺底数据生成器：把 merchant 铺底从 20,001 家扩到 51,500 家，覆盖原有 38 个国家和地区。

产出三份同源文件（改数据只跑这个脚本，不再手改 SQL）：
  source/back_end/chaipay-ms-platform/src/main/resources/seed/merchants.csv
  docs/02-铺底基础数据/02-商户铺底.sql
  docs/02-铺底基础数据/04-商户通道账户.sql

口径与原铺底完全一致：
  商户号     MER + ISO 国家码 + 国家内 4 位顺序号（过 9999 自动 5 位），号段按国家独立递增
  名称       城市 + 品牌词 + 行业词 + 可选门店后缀 +（国家/地区中文名）
  费率/固定费/MCC/风险/状态  按存量数据分布抽样，不另立口径
  国别目标   CN 7,500、US 5,500，其余 36 个市场按存量占比分摊到 51,500

用法：
  python gen_merchants.py            # 生成三份文件
  python gen_merchants.py --db       # 生成文件并补写运行库（商户 + 结算账户）
"""
import csv
import datetime as dt
import hashlib
import os
import random
import sys
from collections import Counter, defaultdict

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.normpath(os.path.join(BASE_DIR, "..", ".."))
CSV_PATH = os.path.join(PROJECT_ROOT, "source", "back_end", "chaipay-ms-platform",
                        "src", "main", "resources", "seed", "merchants.csv")
SQL_MERCHANT = os.path.join(BASE_DIR, "02-商户铺底.sql")
SQL_CHANNEL_ACCOUNT = os.path.join(BASE_DIR, "04-商户通道账户.sql")

TOTAL_TARGET = 51_500
COUNTRY_TARGET = {"CN": 7_500, "US": 5_500}
REST_TARGET = TOTAL_TARGET - sum(COUNTRY_TARGET.values())
RANDOM_SEED = 20261214

# 国家/地区 → (中文名, 城市池)
COUNTRY_META = {
    "CN": ("中国", ["北京", "上海", "广州", "深圳", "杭州", "成都", "重庆", "武汉", "南京", "苏州",
                    "西安", "天津", "长沙", "郑州", "青岛", "宁波", "厦门", "福州", "合肥", "济南",
                    "昆明", "大连", "沈阳", "哈尔滨", "长春", "石家庄", "太原", "南昌", "贵阳", "南宁",
                    "海口", "兰州", "银川", "西宁", "乌鲁木齐", "呼和浩特", "无锡", "佛山", "东莞", "温州",
                    "泉州", "珠海", "中山", "嘉兴", "绍兴", "台州", "金华", "常州", "徐州", "洛阳"]),
    "US": ("美国", ["纽约", "洛杉矶", "旧金山", "西雅图", "芝加哥", "波士顿", "休斯顿", "达拉斯", "迈阿密",
                    "亚特兰大", "丹佛", "拉斯维加斯", "费城", "凤凰城", "圣迭戈", "奥斯汀"]),
    "JP": ("日本", ["东京", "大阪", "名古屋", "横滨", "京都", "神户", "福冈", "札幌", "仙台", "广岛", "千叶", "埼玉"]),
    "SG": ("新加坡", ["新加坡", "狮城", "裕廊", "乌节", "滨海湾", "樟宜", "淡滨尼"]),
    "GB": ("英国", ["伦敦", "曼彻斯特", "爱丁堡", "伯明翰", "利物浦", "格拉斯哥", "利兹", "布里斯托", "剑桥", "牛津"]),
    "DE": ("德国", ["柏林", "慕尼黑", "汉堡", "法兰克福", "科隆", "斯图加特", "杜塞尔多夫", "莱比锡", "德累斯顿", "汉诺威"]),
    "HK": ("中国香港", ["香港", "维港", "铜锣湾", "旺角", "尖沙咀", "中环", "观塘", "沙田", "荃湾", "九龙"]),
    "FR": ("法国", ["巴黎", "里昂", "马赛", "图卢兹", "尼斯", "波尔多", "里尔", "南特", "斯特拉斯堡"]),
    "KR": ("韩国", ["首尔", "釜山", "仁川", "大邱", "光州", "大田", "蔚山", "水原", "济州"]),
    "AU": ("澳大利亚", ["悉尼", "墨尔本", "布里斯班", "珀斯", "阿德莱德", "堪培拉", "黄金海岸"]),
    "BR": ("巴西", ["圣保罗", "里约热内卢", "巴西利亚", "贝洛奥里藏特", "库里蒂巴", "阿雷格里港", "萨尔瓦多"]),
    "CA": ("加拿大", ["多伦多", "温哥华", "蒙特利尔", "卡尔加里", "渥太华", "埃德蒙顿", "魁北克城", "温尼伯"]),
    "NL": ("荷兰", ["阿姆斯特丹", "鹿特丹", "海牙", "乌得勒支", "埃因霍温", "格罗宁根"]),
    "ID": ("印度尼西亚", ["雅加达", "泗水", "万隆", "棉兰", "巴厘岛", "三宝垄"]),
    "ES": ("西班牙", ["马德里", "巴塞罗那", "瓦伦西亚", "塞维利亚", "毕尔巴鄂", "马拉加"]),
    "IT": ("意大利", ["罗马", "米兰", "佛罗伦萨", "都灵", "那不勒斯", "威尼斯", "博洛尼亚"]),
    "TH": ("泰国", ["曼谷", "清迈", "普吉", "芭提雅", "合艾", "清莱"]),
    "MY": ("马来西亚", ["吉隆坡", "槟城", "新山", "马六甲", "怡保", "古晋"]),
    "IN": ("印度", ["孟买", "新德里", "班加罗尔", "金奈", "海得拉巴", "浦那", "加尔各答", "艾哈迈达巴德"]),
    "PH": ("菲律宾", ["马尼拉", "宿务", "达沃", "奎松", "碧瑶", "伊洛伊洛"]),
    "VN": ("越南", ["胡志明市", "河内", "西贡", "岘港", "海防", "芽庄"]),
    "AE": ("阿联酋", ["迪拜", "阿布扎比", "沙迦", "阿治曼", "拉斯海马"]),
    "MX": ("墨西哥", ["墨西哥城", "瓜达拉哈拉", "蒙特雷", "蒂华纳", "普埃布拉", "坎昆"]),
    "TW": ("中国台湾", ["台北", "台中", "高雄", "台南", "新北", "桃园", "新竹"]),
    "PT": ("葡萄牙", ["里斯本", "波尔图", "科英布拉", "布拉加", "法鲁"]),
    "SA": ("沙特阿拉伯", ["利雅得", "吉达", "达曼", "麦加", "麦地那"]),
    "BE": ("比利时", ["布鲁塞尔", "安特卫普", "根特", "布鲁日", "列日"]),
    "IE": ("爱尔兰", ["都柏林", "科克", "戈尔韦", "利默里克"]),
    "PL": ("波兰", ["华沙", "克拉科夫", "罗兹", "弗罗茨瓦夫", "格但斯克"]),
    "SE": ("瑞典", ["斯德哥尔摩", "哥德堡", "马尔默", "乌普萨拉"]),
    "TR": ("土耳其", ["伊斯坦布尔", "安卡拉", "伊兹密尔", "安塔利亚", "布尔萨"]),
    "AT": ("奥地利", ["维也纳", "萨尔茨堡", "格拉茨", "林茨", "因斯布鲁克"]),
    "ZA": ("南非", ["约翰内斯堡", "开普敦", "德班", "比勒陀利亚", "伊丽莎白港"]),
    "FI": ("芬兰", ["赫尔辛基", "坦佩雷", "图尔库", "奥卢"]),
    "CH": ("瑞士", ["苏黎世", "日内瓦", "巴塞尔", "伯尔尼", "洛桑"]),
    "GR": ("希腊", ["雅典", "塞萨洛尼基", "比雷埃夫斯", "伊拉克利翁"]),
    "NO": ("挪威", ["奥斯陆", "卑尔根", "特隆赫姆", "斯塔万格"]),
    "DK": ("丹麦", ["哥本哈根", "奥胡斯", "欧登塞", "奥尔堡"]),
}

BRANDS = [
    "云上", "南风", "溪川", "乔木", "云栖", "井格", "石上", "西窗", "星野", "木叶",
    "山河", "望海", "鹿鸣", "霜桥", "极光", "春江", "万象", "木石", "空谷", "知野",
    "微光", "澜山", "长河", "九章", "晨光", "山海", "晴川", "北岸", "流苏", "沙洲",
    "天青", "松间", "青禾", "白鹭", "长风", "远山", "清溪", "东篱", "半夏", "初雪",
    "流萤", "若水", "拾光", "锦书", "云帆", "星海", "听雨", "疏影", "归屿", "竹里",
    "栖迟", "野渡", "桑野", "漱石", "枕流", "映月", "南栀", "北辰", "秋池", "寒山",
    "江雪", "松屿", "梅坞", "兰亭", "槐序", "榆关", "棠梨", "梵音", "浮生", "白露",
    "惊蛰", "谷雨", "小满", "芒种", "立秋", "处暑", "霜降", "立冬", "大雪", "冬至",
    "青川", "碧梧", "砚台", "墨池", "纸鸢", "烟花", "灯火", "渡口", "松涛", "竹影",
    "水云", "星子", "月白", "风荷", "雨巷", "石桥", "藤桥", "雾隐", "云起", "潮生",
]

MCC_INDUSTRY = {
    "4121": ["出行服务", "网约车服务", "租车服务"],
    "4722": ["旅行服务", "定制旅行", "旅行社"],
    "4814": ["通信服务", "网络服务", "电信营业厅"],
    "5045": ["出口贸易", "信息技术", "商贸"],
    "5085": ["工业配件", "五金机电", "工业用品"],
    "5311": ["免税零售", "百货商店", "购物中心"],
    "5411": ["生鲜超市", "社区超市", "便利超市"],
    "5651": ["潮流服饰", "服饰集合", "时装"],
    "5661": ["鞋履", "运动鞋店", "皮鞋行"],
    "5691": ["买手集合店", "买手店", "精品买手店"],
    "5712": ["家居", "家居生活馆", "家具城"],
    "5722": ["家电", "家电量贩", "电器城"],
    "5732": ["消费电子", "数码", "电子产品"],
    "5734": ["云服务", "软件科技", "数字内容", "信息技术"],
    "5812": ["餐饮", "中餐厅", "餐饮连锁"],
    "5814": ["快餐", "简餐", "咖啡简餐"],
    "5815": ["数字媒体", "影音娱乐", "内容平台"],
    "5912": ["药房", "跨境药房", "大药房"],
    "5941": ["户外装备", "户外用品", "运动户外"],
    "5942": ["图书文具", "书店", "文创文具"],
    "5944": ["珠宝钟表", "腕表行", "珠宝"],
    "5977": ["美妆集合", "美妆", "化妆品"],
    "5992": ["生鲜食品", "食品商行", "进口食品"],
    "5995": ["宠物用品", "宠物生活馆", "宠物用品店"],
    "5999": ["百货商店", "跨境直邮", "精品百货", "综合商城"],
    "7011": ["酒店", "度假酒店", "精品酒店"],
    "7311": ["数字广告", "传媒", "广告传媒"],
    "7372": ["支付科技", "软件科技", "数据服务"],
    "7995": ["娱乐城", "娱乐场", "休闲会所"],
    "7997": ["健身中心", "体育俱乐部", "瑜伽馆"],
    "8011": ["医疗美容", "门诊部", "口腔诊所"],
    "8062": ["医院", "综合医院", "医疗中心"],
    "8299": ["在线教育", "培训中心", "职业技能学校", "教育科技"],
}

STORE_SUFFIX = ["", "", "", "", "分店", "旗舰店", "概念店", "中心店", "体验店", "精品店"]

# 国家 → 通道（主通道 + 本地清算副通道），与 01-商户与通道.sql 的走廊定义一致
CHANNEL_RULES = {
    "US": ["CH_US_CARD"],
    "GB": ["CH_US_CARD", "CH_UK_FASTER"],
    "HK": ["CH_US_CARD"],
    "DE": ["CH_EU_CARD", "CH_SEPA_RAIL"],
    "FR": ["CH_EU_CARD", "CH_SEPA_RAIL"],
    "NL": ["CH_EU_CARD", "CH_SEPA_RAIL"],
    "ES": ["CH_EU_CARD", "CH_SEPA_RAIL"],
    "IT": ["CH_EU_CARD"],
    "BE": ["CH_EU_LOCAL"], "PT": ["CH_EU_LOCAL"], "IE": ["CH_EU_LOCAL"], "AT": ["CH_EU_LOCAL"],
    "FI": ["CH_EU_LOCAL"], "GR": ["CH_EU_LOCAL"], "PL": ["CH_EU_LOCAL"], "SE": ["CH_EU_LOCAL"],
    "NO": ["CH_EU_LOCAL"], "DK": ["CH_EU_LOCAL"], "CH": ["CH_EU_LOCAL"],
    "SG": ["CH_SEA_WALLET"], "TH": ["CH_SEA_WALLET"], "ID": ["CH_SEA_WALLET"],
    "MY": ["CH_SEA_WALLET"], "PH": ["CH_SEA_WALLET"],
    "JP": ["CH_JP_CARD"], "TW": ["CH_JP_CARD"], "KR": ["CH_KR_CARD"],
    "AU": ["CH_APAC_CARD"], "IN": ["CH_APAC_CARD"], "VN": ["CH_APAC_CARD"],
    "CN": ["CH_CN_UNIONPAY"],
    "BR": ["CH_LATAM_CARD"], "MX": ["CH_LATAM_CARD"],
    "CA": ["CH_AMER_CARD"],
    "AE": ["CH_MEA_CARD"], "SA": ["CH_MEA_CARD"], "TR": ["CH_MEA_CARD"], "ZA": ["CH_MEA_CARD"],
}

# 通道侧参数：前缀、子商户前缀、门店前缀、结算周期、通道成本、单笔固定费
CHANNEL_META = {
    "CH_US_CARD": ("USC", None, None, "T1", 180, 30),
    "CH_SEA_WALLET": ("SEA", "SEAS", None, "T1", 90, 0),
    "CH_CN_UNIONPAY": ("UP", None, "UPT", "T1", 70, 10),
    "CH_UK_FASTER": ("UKF", None, None, "T1", 40, 5),
    "CH_EU_CARD": ("EUC", None, None, "T1", 150, 25),
    "CH_SEPA_RAIL": ("SEPA", None, None, "T3", 45, 10),
    "CH_EU_LOCAL": ("EUL", None, None, "T3", 65, 10),
    "CH_JP_CARD": ("JPC", None, None, "T1", 170, 30),
    "CH_KR_CARD": ("KRC", None, None, "T1", 175, 25),
    "CH_APAC_CARD": ("APC", None, "APCT", "T1", 165, 30),
    "CH_LATAM_CARD": ("LAT", "LATS", None, "T3", 210, 20),
    "CH_AMER_CARD": ("AMR", None, None, "T1", 185, 30),
    "CH_MEA_CARD": ("MEA", None, None, "T3", 195, 25),
}

BANK_BY_COUNTRY = {
    "CN": "中国银行", "GB": "Barclays Bank PLC", "HK": "HSBC Hong Kong",
    "JP": "三菱UFJ银行", "SG": "DBS Bank Ltd.", "US": "JPMorgan Chase Bank, N.A.",
}
DEFAULT_BANK = "Citibank, N.A."

TS_FMT = "%Y-%m-%d %H:%M:%S"


def load_rows(path):
    """读取 CSV，返回 (表头, 行列表)。"""
    with open(path, encoding="utf-8", newline="") as f:
        reader = csv.reader(f)
        header = next(reader)
        rows = [r for r in reader if r]
    return header, rows


def baseline_path():
    """扩量基线固定为 2 万家的原始 CSV，保证反复运行结果一致、可复现。"""
    bak = CSV_PATH + ".bak20000"
    return bak if os.path.exists(bak) else CSV_PATH


def build_profile(rows):
    """从存量数据统计各维度分布，新增行按同一分布抽样。"""
    profile = {
        "mcc_fee": defaultdict(list),
        "mcc_risk": defaultdict(Counter),
        "mcc_status": defaultdict(Counter),
        "mcc": Counter(),
        "cur_fixed": defaultdict(list),
        "country_currency": defaultdict(Counter),
        "country_count": Counter(),
    }
    for r in rows:
        _, _, country, currency, mcc, fee, fixed, risk, status, _ = r[:10]
        profile["mcc"][mcc] += 1
        profile["mcc_fee"][mcc].append(int(fee))
        profile["mcc_risk"][mcc][risk] += 1
        profile["mcc_status"][mcc][status] += 1
        profile["cur_fixed"][currency].append(int(fixed))
        profile["country_currency"][country][currency] += 1
        profile["country_count"][country] += 1
    return profile


def weighted_pick(counter, rng):
    total = sum(counter.values())
    hit = rng.uniform(0, total)
    upto = 0
    for key, weight in counter.items():
        upto += weight
        if hit <= upto:
            return key
    return next(iter(counter))


def random_created_at(rng):
    # 六成落在 2026 年（平台增长期），其余铺在 2024-06 ~ 2025 底
    if rng.random() < 0.6:
        start, end = dt.datetime(2026, 1, 1), dt.datetime(2026, 12, 10, 23, 59)
    else:
        start, end = dt.datetime(2024, 6, 1), dt.datetime(2025, 12, 31, 23, 59)
    span = int((end - start).total_seconds())
    return (start + dt.timedelta(seconds=rng.randint(0, span))).strftime(TS_FMT)


def plan_targets(profile):
    """CN/US 固定目标，其余按存量占比分摊剩余额度。"""
    others = [c for c in COUNTRY_META if c not in COUNTRY_TARGET]
    base = sum(profile["country_count"][c] for c in others)
    targets = dict(COUNTRY_TARGET)
    for c in others:
        targets[c] = int(round(REST_TARGET * profile["country_count"][c] / base))
    # 四舍五入误差补到体量最大的市场，保证总数精确
    diff = TOTAL_TARGET - sum(targets.values())
    if diff:
        biggest = max(others, key=lambda c: targets[c])
        targets[biggest] += diff
    return targets


def generate(profile, rng, rows):
    targets = plan_targets(profile)
    used_names = defaultdict(set)
    for r in rows:
        used_names[r[2]].add(r[1])

    max_seq = defaultdict(int)
    for r in rows:
        max_seq[r[2]] = max(max_seq[r[2]], int(r[0][len("MER") + 2:]))

    new_rows = []
    for country in sorted(targets):
        need = targets[country] - profile["country_count"][country]
        if need <= 0:
            continue
        name_cn, cities = COUNTRY_META[country]
        currency = profile["country_currency"][country].most_common(1)[0][0]
        mcc_pool = list(profile["mcc"].keys())
        mcc_weights = [profile["mcc"][m] for m in mcc_pool]
        next_seq = max_seq[country] + 1
        for _ in range(need):
            mcc = rng.choices(mcc_pool, weights=mcc_weights, k=1)[0]
            for _try in range(8):
                name = (f"{rng.choice(cities)}{rng.choice(BRANDS)}"
                        f"{rng.choice(MCC_INDUSTRY.get(mcc, ['商贸']))}"
                        f"{rng.choice(STORE_SUFFIX)}（{name_cn}）")
                if name not in used_names[country]:
                    break
            used_names[country].add(name)
            fee = min(355, max(165, rng.choice(profile["mcc_fee"][mcc]) + rng.choice([-5, -3, 0, 0, 2, 5])))
            fixed = rng.choice(profile["cur_fixed"][currency])
            risk = weighted_pick(profile["mcc_risk"][mcc], rng)
            status = weighted_pick(profile["mcc_status"][mcc], rng)
            seq = next_seq
            next_seq += 1
            merchant_no = f"MER{country}{seq:04d}"
            new_rows.append([merchant_no, name, country, currency, mcc,
                             str(fee), str(fixed), risk, status, random_created_at(rng)])
    return new_rows, targets


def write_csv(header, rows):
    with open(CSV_PATH, "w", encoding="utf-8", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(header)
        writer.writerows(rows)


def write_merchant_sql(rows):
    header = (
        f"-- 铺底商户数据：{len(rows)} 家，覆盖流向地图上 38 个国家/地区\n"
        "-- 库：chaipay    说明：本文件由 seed/merchants.csv 生成，两者内容一致；空库启动时 SeedData 也会读同一份 CSV 补铺，这份脚本用于手工初始化或老库对齐。\n"
        "-- 商户号规则：MER + ISO-3166 注册国 + 国家内 4 位顺序号（超过 9999 自动进位），号段按国家独立递增。\n"
        "-- 费率口径：交易手续费率按行业基准 ± 抖动（1.65%~3.55%），固定手续费按结算币种最小单位。\n\n"
        "USE `chaipay`;\n\n"
        "INSERT INTO `merchant` (`id`, `merchant_no`, `name`, `country`, `settlement_currency`, `fee_rate_bps`, `fixed_fee_minor`, `mcc`, `risk_level`, `status`, `created_at`) VALUES\n"
    )
    lines = []
    for idx, r in enumerate(rows, start=1):
        mno, name, country, currency, mcc, fee, fixed, risk, status, created = r
        lines.append(f"({idx}, '{mno}', '{name}', '{country}', '{currency}', {fee}, {fixed}, '{mcc}', '{risk}', '{status}', '{created}')")
    with open(SQL_MERCHANT, "w", encoding="utf-8", newline="\n") as f:
        f.write(header + ",\n".join(lines) + ";\n")


def hash10(*parts):
    digest = hashlib.md5("|".join(parts).encode("utf-8")).hexdigest()
    return str(int(digest, 16) % 10_000_000_000).zfill(10)


def write_channel_account_sql(rows):
    header = (
        "-- 铺底基础数据：商户在通道侧的账户映射（商户 × 通道）\n"
        f"-- 库：chaipay    说明：本文件由 02-商户铺底.sql 生成，{len(rows)} 家商户全部有主通道，EUR/GBP 走廊再加一条本地清算副通道。\n"
        "-- 规则：国家 → 主通道（PRIMARY）一一对应；通道侧商户号按通道前缀 + 商户号散列生成，保证同商户同通道恒定。\n"
        "-- 状态：商户 ACTIVE→ACTIVE，SUSPENDED→SUSPENDED，CLOSED→DISABLED；进件时间取商户创建时间 + 2~6 天。\n"
        "-- 用途：手工初始化或老库对齐；通道本身见 01-商户与通道.sql。\n\n"
        "USE `chaipay`;\n\n"
        "INSERT INTO `channel_account` (`id`, `channel_code`, `merchant_no`, `channel_merchant_no`, `channel_sub_merchant_no`, `channel_store_no`, `settle_currency`, `settle_cycle`, `cost_rate_bps`, `fixed_fee_minor`, `status`, `onboard_at`, `created_at`) VALUES\n"
    )
    status_map = {"ACTIVE": "ACTIVE", "SUSPENDED": "SUSPENDED", "CLOSED": "DISABLED"}
    lines = []
    acc_id = 0
    for r in rows:
        mno, _, country, currency, _, _, _, _, status, created = r
        created_dt = dt.datetime.strptime(created, TS_FMT)
        for channel in CHANNEL_RULES.get(country, ["CH_US_CARD"]):
            prefix, sub_prefix, store_prefix, cycle, cost, fixed = CHANNEL_META[channel]
            acc_id += 1
            cmno = prefix + hash10(channel, mno)
            sub_no = f"'{sub_prefix}{hash10(channel + 'S', mno)}'" if sub_prefix else "NULL"
            store_no = f"'{store_prefix}{hash10(channel + 'T', mno)}'" if store_prefix else "NULL"
            onboard = created_dt + dt.timedelta(days=(acc_id % 5) + 2)
            lines.append(
                f"({acc_id}, '{channel}', '{mno}', '{cmno}', {sub_no}, {store_no}, '{currency}', "
                f"'{cycle}', {cost}, {fixed}, '{status_map.get(status, 'ACTIVE')}', "
                f"'{onboard.strftime(TS_FMT)}', '{created}')"
            )
    with open(SQL_CHANNEL_ACCOUNT, "w", encoding="utf-8", newline="\n") as f:
        f.write(header + ",\n".join(lines) + ";\n")
    return acc_id


# ---------------- 运行库补写 ----------------

DB_CONF = dict(host="192.168.88.132", port=3306, user="xz_feng", password="Feng123456!",
               database="chaipay", charset="utf8mb4")

SNOW_EPOCH = 1577836800000  # 2020-01-01，与业务雪花号同量级
_last_ms = [0]
_seq = [0]


def snowflake():
    now = int(dt.datetime.now().timestamp() * 1000)
    if now == _last_ms[0]:
        _seq[0] = (_seq[0] + 1) & 0xFFF
    else:
        _last_ms[0] = now
        _seq[0] = 0
    return ((now - SNOW_EPOCH) << 22) | (7 << 12) | _seq[0]


def push_to_db(all_rows, rng):
    import pymysql
    conn = pymysql.connect(**DB_CONF, autocommit=False)
    try:
        cur = conn.cursor()
        cur.execute("SELECT merchant_no FROM merchant")
        existing = {r[0] for r in cur.fetchall()}
        todo = [r for r in all_rows if r[0] not in existing]
        print(f"库内已有 {len(existing)} 家，CSV 共 {len(all_rows)} 家，本次待写 {len(todo)} 家")

        sql_merchant = """
            INSERT IGNORE INTO merchant
                (merchant_no, name, country, settlement_currency, mcc, fee_rate_bps,
                 fixed_fee_minor, risk_level, status, created_at, reserve_hold_days,
                 reserve_rate_bps, api_secret, app_id, webhook_url, auto_payout,
                 min_payout_minor, settle_cycle)
            VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,0,0,%s,%s,NULL,b'0',0,'T1')
        """
        sql_settle = """
            INSERT IGNORE INTO merchant_settle_account
                (id, account_name, account_no, bank_country, bank_name, created_at,
                 currency, merchant_no, review_note, reviewed_at, reviewed_by,
                 status, submitted_by, updated_at)
            VALUES (%s,%s,%s,%s,%s,%s,%s,%s,NULL,NULL,NULL,'ACTIVE','system',%s)
        """
        now = dt.datetime.now()
        batch_m, batch_s = [], []
        written = 0
        for r in todo:
            mno, name, country, currency, mcc, fee, fixed, risk, status, created = r
            secret = "sk_live_" + hashlib.md5(f"secret|{mno}".encode()).hexdigest()
            app_id = "APP" + hashlib.md5(f"app|{mno}".encode()).hexdigest()[:16].upper()
            batch_m.append((mno, name, country, currency, mcc, int(fee), int(fixed),
                            risk, status, created, secret, app_id))
            account_no = "62" + str(rng.randint(10 ** 13, 10 ** 14 - 1))
            batch_s.append((snowflake(), name, account_no, country,
                            BANK_BY_COUNTRY.get(country, DEFAULT_BANK), now,
                            currency, mno, now))
            if len(batch_m) >= 500:
                cur.executemany(sql_merchant, batch_m)
                cur.executemany(sql_settle, batch_s)
                written += len(batch_m)
                batch_m.clear()
                batch_s.clear()
        if batch_m:
            cur.executemany(sql_merchant, batch_m)
            cur.executemany(sql_settle, batch_s)
            written += len(batch_m)
        conn.commit()
        cur.execute("SELECT COUNT(*) FROM merchant")
        total = cur.fetchone()[0]
        cur.execute("SELECT COUNT(*) FROM merchant_settle_account")
        settle_total = cur.fetchone()[0]
        print(f"已写入 {written} 家；库内商户 {total} 家，结算账户 {settle_total} 条")
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def main():
    rng = random.Random(RANDOM_SEED)
    base = baseline_path()
    header, rows = load_rows(base)
    print(f"基线：{os.path.basename(base)}，{len(rows)} 家")
    profile = build_profile(rows)
    new_rows, targets = generate(profile, rng, rows)
    all_rows = rows + new_rows
    write_csv(header, all_rows)
    write_merchant_sql(all_rows)
    acc_count = write_channel_account_sql(all_rows)
    print(f"商户 {len(rows)} + 新增 {len(new_rows)} = {len(all_rows)} 家")
    print(f"通道账户 {acc_count} 条")
    print("国别分布 Top12：" + ", ".join(
        f"{c}={targets[c]}" for c in sorted(targets, key=lambda x: -targets[x])[:12]))
    if "--db" in sys.argv:
        push_to_db(all_rows, rng)


if __name__ == "__main__":
    main()
