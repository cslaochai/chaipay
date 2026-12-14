package com.chaipay.settlement.seed;

import com.chaipay.common.util.IdGen;
import com.chaipay.settlement.entity.FileTemplate;
import com.chaipay.settlement.entity.ReconRule;
import com.chaipay.settlement.repository.FileTemplateRepository;
import com.chaipay.settlement.repository.ReconRuleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 对账运营铺底：空库时灌一组能直接跑的规则与文件模板。
 *
 * <p>容差按渠道类型给：卡组织按分取整，2 分；银行通道对账精确到分，0 分；
 * 本地钱包因为涉及汇率折算，放到 5 分。
 */
@Component
@Order(31)
public class ReconSeedData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReconSeedData.class);

    private final ReconRuleRepository rules;
    private final FileTemplateRepository templates;

    public ReconSeedData(ReconRuleRepository rules, FileTemplateRepository templates) {
        this.rules = rules;
        this.templates = templates;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (rules.count() == 0) {
            seedRule("CH_US_CARD", 2, 10);
            seedRule("CH_EU_CARD", 2, 20);
            seedRule("CH_SEPA_RAIL", 0, 30);
            seedRule("CH_SEA_WALLET", 5, 40);
            log.info("recon seed: 对账规则铺底完成");
        }
        if (templates.count() == 0) {
            seedTemplate("渠道对账单（CSV）", "CSV", ",", "UTF-8");
            seedTemplate("银行回单（TXT）", "TXT", "|", "GBK");
            log.info("recon seed: 对账文件模板铺底完成");
        }
    }

    /**
     * 灌一条通道级规则。
     *
     * @param channelCode   通道编码
     * @param toleranceMinor 金额容差（分）
     * @param priority      优先级
     */
    private void seedRule(String channelCode, long toleranceMinor, int priority) {
        ReconRule rule = new ReconRule();
        rule.setRuleNo(IdGen.next("RRL"));
        rule.setScope("CHANNEL");
        rule.setScopeRef(channelCode);
        rule.setMatchField("channelRef");
        rule.setToleranceMinor(toleranceMinor);
        rule.setPriority(priority);
        rule.setStatus("ENABLED");
        rules.save(rule);
    }

    /**
     * 灌一个文件模板。
     *
     * @param name      模板名称
     * @param fileType  文件类型
     * @param delimiter 分隔符
     * @param encoding  编码
     */
    private void seedTemplate(String name, String fileType, String delimiter, String encoding) {
        FileTemplate template = new FileTemplate();
        template.setTemplateNo(IdGen.next("TPL"));
        template.setTemplateName(name);
        template.setFileType(fileType);
        template.setDelimiter(delimiter);
        template.setEncoding(encoding);
        templates.save(template);
    }
}