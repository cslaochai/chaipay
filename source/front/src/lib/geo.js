/**
 * 地图点位坐标表。后端链路只回国家码 / 城市名，名称与经纬度在前端集中维护，
 * 避免后端背一张地理字典。坐标为城市/国家中心点经纬度，仅用于打点与连线。
 */

/** 境外参与方：ISO-3166 alpha-2 -> 中文名 + 经纬度 */
export const WORLD_NODES = {
  US: { name: '美国', coord: [-98.5, 39.8] },
  GB: { name: '英国', coord: [-0.12, 51.5] },
  DE: { name: '德国', coord: [10.4, 51.1] },
  FR: { name: '法国', coord: [2.35, 48.86] },
  HK: { name: '中国香港', coord: [114.17, 22.32] },
  SG: { name: '新加坡', coord: [103.82, 1.35] },
  TH: { name: '泰国', coord: [100.5, 13.76] },
  ID: { name: '印度尼西亚', coord: [113.92, -0.79] },
  MY: { name: '马来西亚', coord: [101.98, 4.21] },
  PH: { name: '菲律宾', coord: [121.98, 12.88] },
  ES: { name: '西班牙', coord: [-3.7, 40.42] },
  IT: { name: '意大利', coord: [12.56, 41.9] },
  NL: { name: '荷兰', coord: [4.9, 52.37] },
  JP: { name: '日本', coord: [139.69, 35.69] },
  KR: { name: '韩国', coord: [126.98, 37.57] },
  VN: { name: '越南', coord: [105.85, 21.03] },
  AE: { name: '阿联酋', coord: [54.37, 24.45] },
  AU: { name: '澳大利亚', coord: [133.78, -25.27] },
  CA: { name: '加拿大', coord: [-106.35, 56.13] },
  PT: { name: '葡萄牙', coord: [-8.22, 39.4] },
  BE: { name: '比利时', coord: [4.47, 50.5] },
  AT: { name: '奥地利', coord: [14.55, 47.52] },
  IE: { name: '爱尔兰', coord: [-8.24, 53.41] },
  FI: { name: '芬兰', coord: [25.75, 61.92] },
  GR: { name: '希腊', coord: [21.82, 39.07] },
  IN: { name: '印度', coord: [78.96, 20.59] },
  BR: { name: '巴西', coord: [-51.93, -14.24] },
  MX: { name: '墨西哥', coord: [-102.55, 23.63] },
  ZA: { name: '南非', coord: [22.94, -30.56] },
  TR: { name: '土耳其', coord: [35.24, 38.96] },
  SE: { name: '瑞典', coord: [18.64, 60.13] },
  PL: { name: '波兰', coord: [19.15, 51.92] },
  DK: { name: '丹麦', coord: [9.5, 56.26] },
  NO: { name: '挪威', coord: [8.47, 60.47] },
  CH: { name: '瑞士', coord: [8.23, 46.82] },
  SA: { name: '沙特阿拉伯', coord: [45.08, 23.89] },
  CN: { name: '中国', coord: [104.2, 35.86] }
}

/** 世界地图底图上的英文国名 -> 中文，鼠标悬停和标签都走这套，不让人看见英文 */
export const WORLD_NAME_CN = {
  'United States': '美国', 'United States of America': '美国', 'United Kingdom': '英国',
  Germany: '德国', France: '法国', Netherlands: '荷兰', Spain: '西班牙', Italy: '意大利',
  Portugal: '葡萄牙', Belgium: '比利时', Austria: '奥地利', Ireland: '爱尔兰',
  Finland: '芬兰', Greece: '希腊', Poland: '波兰', Sweden: '瑞典', Norway: '挪威',
  Denmark: '丹麦', Switzerland: '瑞士', Czechia: '捷克', 'Czech Rep.': '捷克',
  Hungary: '匈牙利', Romania: '罗马尼亚', Turkey: '土耳其', Russia: '俄罗斯',
  China: '中国', 'Hong Kong': '中国香港', Macao: '中国澳门', Taiwan: '中国台湾',
  Japan: '日本', 'South Korea': '韩国', 'Korea': '韩国', Mongolia: '蒙古',
  Singapore: '新加坡', Malaysia: '马来西亚', Thailand: '泰国', Indonesia: '印度尼西亚',
  Philippines: '菲律宾', Vietnam: '越南', Cambodia: '柬埔寨', Myanmar: '缅甸',
  India: '印度', Pakistan: '巴基斯坦', Bangladesh: '孟加拉国', 'Sri Lanka': '斯里兰卡',
  Australia: '澳大利亚', 'New Zealand': '新西兰', Canada: '加拿大', Mexico: '墨西哥',
  Brazil: '巴西', Argentina: '阿根廷', Chile: '智利', Peru: '秘鲁', Colombia: '哥伦比亚',
  'United Arab Emirates': '阿联酋', 'Saudi Arabia': '沙特阿拉伯', Qatar: '卡塔尔',
  Kuwait: '科威特', Israel: '以色列', Egypt: '埃及', 'South Africa': '南非',
  Nigeria: '尼日利亚', Kenya: '肯尼亚', Morocco: '摩洛哥'
}

/**
 * 跨境落地节点（上海）：人民币跨境清算走 CIPS，运营机构跨境银行间支付清算公司注册在上海，
 * 境外买家的钱最后是在这里做「一点接入、集中清算」。
 */
export const CROSS_SETTLE = {
  code: 'CN-SH',
  name: '上海·CIPS 跨境清算',
  coord: [121.47, 31.23]
}

/**
 * 境内本币落地节点（北京）：大额实时、小额批量、网上支付跨行清算都归央行清算总中心，
 * 国内收单与院内扫码的钱最后汇到北京，不是上海。
 */
export const DOMESTIC_CLEARING = {
  code: 'CN-BJ',
  name: '北京·央行清算总中心',
  coord: [116.4, 39.9]
}

/** 国内患者侧城市池 -> 经纬度，与后端散列城市池保持一致 */
export const DOMESTIC_CITY_COORD = {
  '长沙': [112.98, 28.19],
  '北京': [116.4, 39.9],
  '上海': [121.47, 31.23],
  '广州': [113.26, 23.13],
  '深圳': [114.06, 22.55],
  '杭州': [120.15, 30.28],
  '成都': [104.07, 30.57],
  '武汉': [114.3, 30.59],
  '南京': [118.78, 32.06],
  '重庆': [106.55, 29.56],
  '西安': [108.94, 34.34],
  '郑州': [113.63, 34.75],
  '福州': [119.3, 26.08],
  '济南': [117.0, 36.65],
  '合肥': [117.28, 31.86],
  '南昌': [115.86, 28.68],
  '昆明': [102.83, 24.88],
  '贵阳': [106.71, 26.57],
  '沈阳': [123.43, 41.8],
  '哈尔滨': [126.53, 45.8],
  '南宁': [108.37, 22.82],
  '兰州': [103.83, 36.06]
}
