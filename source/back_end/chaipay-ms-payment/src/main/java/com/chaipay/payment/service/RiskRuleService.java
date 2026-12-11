package com.chaipay.payment.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.common.util.IdGen;
import com.chaipay.fx.support.CurrencyMeta;
import com.chaipay.payment.entity.RiskRule;
import com.chaipay.payment.mapper.RiskRuleMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 风控规则：运营在页面上配阈值，收单前按优先级逐条求值，第一条命中即生效。
 * 表达式只支持「字段 运算符 值」用 && 连接，够覆盖限额、地区、卡段、商户等级四类常用规则。
 */
@Service
public class RiskRuleService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RiskRuleService.class);

    /** 支持的条件形态：amount > 50000、country in (IR,KP)、riskLevel == HIGH */
    private static final Pattern TERM =
            Pattern.compile("^(\\w+)\\s*(>=|<=|==|!=|>|<|in)\\s*(.+)$", Pattern.CASE_INSENSITIVE);

    private static final Set<String> FIELDS = Set.of("amount", "country", "cardbin", "currency", "risklevel");

    private final RiskRuleMapper rules;

    public RiskRuleService(RiskRuleMapper rules) {
        this.rules = rules;
    }

    /**
     * 启动后铺一条停用的示例规则：不改变现有放行结果，页面上可直接启用做演示。
     */
    @Override
    public void run(ApplicationArguments args) {
        seed();
    }

    private void seed() {
        if (rules.selectCount(null) > 0) {
            return;
        }
        RiskRule rule = new RiskRule();
        rule.setRuleNo("RRL-DEMO-REVIEW");
        rule.setRuleName("大额交易转人工复核");
        rule.setRuleGroup(Enums.RiskRuleGroup.LIMIT);
        rule.setExpression("amount > 20000");
        rule.setAction(Enums.RiskAction.REVIEW);
        rule.setPriority(100);
        rule.setEnabled(false);
        rules.insert(rule);
        log.info("risk rule seed: 1 demo rule created");
    }

    /**
     * 规则列表：每个规则号只返回最新版本，按优先级排序。
     */
    public List<RiskRule> list() {
        Map<String, RiskRule> latest = new LinkedHashMap<>();
        for (RiskRule rule : rules.selectList(Wrappers.<RiskRule>lambdaQuery()
                .orderByAsc(RiskRule::getRuleNo)
                .orderByDesc(RiskRule::getVersion))) {
            latest.putIfAbsent(rule.getRuleNo(), rule);
        }
        return latest.values().stream()
                .sorted(Comparator.comparingInt(RiskRule::getPriority))
                .toList();
    }

    /**
     * 新增或修改规则：改表达式不覆盖原行，旧版本停用、版本号 +1。
     *
     * @param ruleNo     规则号，空表示新增
     * @param ruleName   规则名称
     * @param group      分组
     * @param expression 表达式
     * @param action     命中动作
     * @param priority   优先级，数字小的先执行
     * @return 生效的新版本
     */
    @Transactional
    public RiskRule save(String ruleNo, String ruleName, String group, String expression,
                         String action, Integer priority) {
        if (ruleName == null || ruleName.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "规则名称不能为空");
        }
        validateExpression(expression);
        Enums.RiskRuleGroup ruleGroup = parseEnum(Enums.RiskRuleGroup.class, group,
                Enums.RiskRuleGroup.FRAUD, "规则分组");
        Enums.RiskAction ruleAction = parseEnum(Enums.RiskAction.class, action,
                Enums.RiskAction.REVIEW, "命中动作");
        int order = priority == null ? 100 : Math.max(1, priority);

        int version = 1;
        String no = ruleNo == null ? "" : ruleNo.trim();
        if (!no.isEmpty()) {
            List<RiskRule> history = rules.selectList(Wrappers.<RiskRule>lambdaQuery()
                    .eq(RiskRule::getRuleNo, no)
                    .orderByDesc(RiskRule::getVersion));
            if (!history.isEmpty()) {
                version = history.getFirst().getVersion() + 1;
                for (RiskRule old : history) {
                    old.setEnabled(false);
                    old.setEffectiveTo(LocalDateTime.now());
                    rules.updateById(old);
                }
            }
        } else {
            no = IdGen.next("RRL");
        }

        RiskRule rule = new RiskRule();
        rule.setRuleNo(no);
        rule.setRuleName(ruleName.trim());
        rule.setRuleGroup(ruleGroup);
        rule.setExpression(expression.trim());
        rule.setAction(ruleAction);
        rule.setPriority(order);
        rule.setVersion(version);
        rule.setEnabled(true);
        rules.insert(rule);
        log.info("risk rule saved no={} version={} action={} expr={}",
                rule.getRuleNo(), version, rule.getAction(), rule.getExpression());
        return rule;
    }

    /**
     * 启用 / 停用规则，只动最新版本。
     *
     * @param ruleNo 规则号
     * @return 更新后的规则
     */
    @Transactional
    public RiskRule toggle(String ruleNo) {
        RiskRule rule = latest(ruleNo);
        rule.setEnabled(!Boolean.TRUE.equals(rule.getEnabled()));
        rules.updateById(rule);
        return rule;
    }

    /**
     * 收单前求值：按优先级取第一条命中的启用规则。
     *
     * @param ctx 交易上下文
     * @return 命中结果，全部不命中返回 null
     */
    public Hit evaluate(Ctx ctx) {
        LocalDateTime now = LocalDateTime.now();
        for (RiskRule rule : rules.selectList(Wrappers.<RiskRule>lambdaQuery()
                .eq(RiskRule::getEnabled, true)
                .orderByAsc(RiskRule::getPriority)
                .orderByAsc(RiskRule::getId))) {
            if (rule.getEffectiveFrom() != null && rule.getEffectiveFrom().isAfter(now)) {
                continue;
            }
            if (rule.getEffectiveTo() != null && rule.getEffectiveTo().isBefore(now)) {
                continue;
            }
            boolean hit;
            try {
                hit = matches(rule.getExpression(), ctx);
            } catch (RuntimeException e) {
                log.warn("risk rule {} expression invalid: {}", rule.getRuleNo(), e.getMessage());
                continue;
            }
            if (hit) {
                return new Hit(rule.getRuleNo(), rule.getRuleName(), rule.getAction(),
                        scoreOf(rule.getAction()), rule.getExpression());
            }
        }
        return null;
    }

    /**
     * 表达式试算：页面上改完规则先跑一遍，避免上线才发现写错。
     *
     * @param expression 表达式
     * @param amount     金额，货币主单位
     * @param country    国家
     * @param cardBin    卡 BIN
     * @param riskLevel  商户风险等级
     * @return 是否命中
     */
    public boolean test(String expression, BigDecimal amount, String country, String cardBin, String riskLevel) {
        validateExpression(expression);
        Enums.RiskLevel level = null;
        if (riskLevel != null && !riskLevel.isBlank()) {
            try {
                level = Enums.RiskLevel.valueOf(riskLevel.trim().toUpperCase(Locale.ROOT));
            } catch (RuntimeException ignored) {
                level = null;
            }
        }
        long minor = amount == null ? 0L : amount.movePointRight(2).longValue();
        return matches(expression, new Ctx(minor, "CNY", country, cardBin, level));
    }

    /* ---------------- 表达式求值 ---------------- */

    /**
     * 整条表达式求值：&& 连接的每个条件都要成立。
     *
     * @param expression 表达式
     * @param ctx        交易上下文
     * @return 是否命中
     */
    public boolean matches(String expression, Ctx ctx) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        for (String term : expression.split("&&")) {
            if (!termMatches(term.trim(), ctx)) {
                return false;
            }
        }
        return true;
    }

    private boolean termMatches(String term, Ctx ctx) {
        Matcher matcher = TERM.matcher(term);
        if (!matcher.matches()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "表达式无法解析：" + term);
        }
        String field = matcher.group(1).toLowerCase(Locale.ROOT);
        String op = matcher.group(2).toLowerCase(Locale.ROOT);
        String value = matcher.group(3).trim();
        return switch (field) {
            case "amount" -> compareNumber(ctx.amountMajor(), op, value);
            case "country" -> compareText(ctx.country(), op, value);
            case "cardbin" -> compareText(ctx.cardBin(), op, value);
            case "currency" -> compareText(ctx.currency(), op, value);
            case "risklevel" -> compareText(ctx.riskLevel() == null ? "" : ctx.riskLevel().name(), op, value);
            default -> throw new BizException(HttpStatus.BAD_REQUEST, "不支持的规则字段：" + field);
        };
    }

    private boolean compareNumber(BigDecimal actual, String op, String raw) {
        int cmp = actual.compareTo(new BigDecimal(raw));
        return switch (op) {
            case ">" -> cmp > 0;
            case ">=" -> cmp >= 0;
            case "<" -> cmp < 0;
            case "<=" -> cmp <= 0;
            case "==" -> cmp == 0;
            case "!=" -> cmp != 0;
            default -> throw new BizException(HttpStatus.BAD_REQUEST, "金额字段不支持运算符：" + op);
        };
    }

    private boolean compareText(String actual, String op, String raw) {
        String value = actual == null ? "" : actual;
        return switch (op) {
            case "in" -> splitValues(raw).stream().anyMatch(v -> v.equalsIgnoreCase(value));
            case "==" -> value.equalsIgnoreCase(unquote(raw));
            case "!=" -> !value.equalsIgnoreCase(unquote(raw));
            default -> throw new BizException(HttpStatus.BAD_REQUEST, "文本字段只支持 in / == / !=");
        };
    }

    /* ---------------- 校验 ---------------- */

    private void validateExpression(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, "规则表达式不能为空");
        }
        for (String term : expression.split("&&")) {
            String body = term.trim();
            Matcher matcher = TERM.matcher(body);
            if (!matcher.matches()) {
                throw new BizException(HttpStatus.BAD_REQUEST,
                        "表达式无法解析：" + body + "（示例：amount > 50000 && country in (IR,KP)）");
            }
            String field = matcher.group(1).toLowerCase(Locale.ROOT);
            String op = matcher.group(2).toLowerCase(Locale.ROOT);
            String value = matcher.group(3).trim();
            if (!FIELDS.contains(field)) {
                throw new BizException(HttpStatus.BAD_REQUEST,
                        "不支持的规则字段：" + matcher.group(1) + "（可用 amount / country / cardBin / currency / riskLevel）");
            }
            if ("amount".equals(field)) {
                if ("in".equals(op)) {
                    throw new BizException(HttpStatus.BAD_REQUEST, "amount 不支持 in，请用 > < >= <= == !=");
                }
                try {
                    new BigDecimal(value);
                } catch (NumberFormatException e) {
                    throw new BizException(HttpStatus.BAD_REQUEST, "amount 的比较值必须是数字：" + value);
                }
            } else if ("in".equals(op) && splitValues(value).isEmpty()) {
                throw new BizException(HttpStatus.BAD_REQUEST, "in 的取值不能为空：" + value);
            }
        }
    }

    private List<String> splitValues(String raw) {
        String value = raw.trim();
        if (value.startsWith("(") && value.endsWith(")")) {
            value = value.substring(1, value.length() - 1);
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private String unquote(String raw) {
        String value = raw.trim();
        if (value.length() > 1 && (value.startsWith("'") || value.startsWith("\""))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private RiskRule latest(String ruleNo) {
        List<RiskRule> versions = rules.selectList(Wrappers.<RiskRule>lambdaQuery()
                .eq(RiskRule::getRuleNo, ruleNo)
                .orderByDesc(RiskRule::getVersion));
        if (versions.isEmpty()) {
            throw new BizException(HttpStatus.NOT_FOUND, "风控规则不存在：" + ruleNo);
        }
        return versions.getFirst();
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback, String label) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BizException(HttpStatus.BAD_REQUEST, "无效的" + label + "：" + value);
        }
    }

    private int scoreOf(Enums.RiskAction action) {
        return switch (action) {
            case PASS -> 0;
            case CHALLENGE_3DS -> 30;
            case REVIEW -> 50;
            case REJECT -> 90;
        };
    }

    /** 求值上下文：金额按最小单位传，主单位由币种精度换算。 */
    public record Ctx(long amountMinor, String currency, String country, String cardBin,
                      Enums.RiskLevel riskLevel) {

        /** 金额主单位，规则里写 50000 就是 5 万。 */
        public BigDecimal amountMajor() {
            int decimals = CurrencyMeta.decimals(currency == null ? "CNY" : currency);
            return BigDecimal.valueOf(amountMinor).movePointLeft(decimals);
        }
    }

    /** 命中结果：动作、分数与可解释理由都给到调用方。 */
    public record Hit(String ruleNo, String ruleName, Enums.RiskAction action, int score, String expression) {
    }
}
