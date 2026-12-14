package com.chaipay.channel.chaibank;

import com.chaipay.channel.chaibank.ChaiBankDtos.BankAccount;
import com.chaipay.channel.chaibank.ChaiBankDtos.BankAuth;
import com.chaipay.channel.chaibank.ChaiBankDtos.BankPayout;
import com.chaipay.channel.chaibank.ChaiBankDtos.CardAuthCommand;
import com.chaipay.channel.chaibank.ChaiBankDtos.CreditCommand;
import com.chaipay.channel.chaibank.ChaiBankDtos.PayoutCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 银行对接包一层业务语义：清算入账、商户出款、出款进度。
 *
 * <p>这里刻意不让异常往上冒：银行没起、网络抖动都不该把平台的记账事务带崩。
 * 出款提交失败会返回失败结果，由调用方决定是置失败还是留待人工。
 */
@Service
public class ChaiBankService {

    private static final Logger log = LoggerFactory.getLogger(ChaiBankService.class);

    private final ChaiBankClient client;
    private final ChaiBankProperties properties;

    public ChaiBankService(ChaiBankClient client, ChaiBankProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    /** 是否启用真实银行对接。 */
    public boolean enabled() {
        return properties.enabled();
    }

    /**
     * 清算净额入备付金户，按批次号幂等，重复跑批不会重复入账。
     *
     * @param batchNo  清算批次号
     * @param currency 币种
     * @param netMinor 净额（分）
     * @return 是否入账成功
     */
    public boolean creditSettlement(String batchNo, String currency, long netMinor) {
        if (!properties.enabled() || netMinor <= 0) {
            return false;
        }
        try {
            BankAccount account = client.credit(new CreditCommand(properties.settleAccount(), netMinor, currency,
                    batchNo, "ACQUIRING_SETTLE", "ChaiPay 收单清算", "清算批次 " + batchNo));
            log.info("chaibank settle credit ok batch={} net={} balance={}", batchNo, netMinor,
                     account == null ? null : account.balanceMinor());
            return true;
        } catch (RuntimeException e) {
            log.warn("chaibank settle credit failed batch={} net={} reason={}", batchNo, netMinor, e.getMessage());
            return false;
        }
    }

    /**
     * 提交出款到银行。
     *
     * @param payoutNo       平台出款单号，直接当银行指令号用，双向可追
     * @param merchantNo     商户号
     * @param currency       币种
     * @param amountMinor    金额（分）
     * @param payeeAccountNo 商户收款账号
     * @return 提交结果
     */
    public PayoutSubmit submitPayout(String payoutNo, String merchantNo, String currency,
                                     long amountMinor, String payeeAccountNo) {
        if (!properties.enabled()) {
            return PayoutSubmit.skipped();
        }
        try {
            BankPayout payout = client.submitPayout(new PayoutCommand(payoutNo, properties.settleAccount(),
                    "商户 " + merchantNo, payeeAccountNo, properties.payoutBank(), amountMinor, currency,
                    "商户结算出款 " + merchantNo));
            log.info("chaibank payout submitted no={} status={} receipt={}", payoutNo,
                     payout == null ? null : payout.status(), payout == null ? null : payout.receiptNo());
            return new PayoutSubmit(true, payout == null ? null : payout.receiptNo(),
                    payout == null ? "ACCEPTED" : payout.status(), "银行已受理");
        } catch (RuntimeException e) {
            log.warn("chaibank payout submit failed no={} reason={}", payoutNo, e.getMessage());
            return new PayoutSubmit(false, null, null, e.getMessage());
        }
    }

    /**
     * 查银行出款进度。
     *
     * @param payoutNo 指令号
     * @return 银行侧单据，查不到返回 null
     */
    public BankPayout payoutStatus(String payoutNo) {
        if (!properties.enabled()) {
            return null;
        }
        try {
            return client.payout(payoutNo);
        } catch (RuntimeException e) {
            log.warn("chaibank payout query failed no={} reason={}", payoutNo, e.getMessage());
            return null;
        }
    }

    /** 银行账户，IDE 联调与排障用。 */
    public List<BankAccount> accounts() {
        return client.accounts();
    }

    /** 发卡行授权，直连测试用。 */
    public BankAuth authorize(CardAuthCommand command) {
        return client.authorize(command);
    }

    /** 3DS 挑战结果回填。 */
    public BankAuth challenge(String authNo, boolean approve) {
        return client.challenge(authNo, approve);
    }

    /** 3DS2 发起认证，收单方代商户向发卡行要挑战。 */
    public ChaiBankDtos.ThreeDsSession threeDsStart(String authNo, String deviceChannel) {
        return client.threeDsStart(authNo, deviceChannel);
    }

    /** 3DS2 提交挑战码。 */
    public ChaiBankDtos.ThreeDsSession threeDsChallenge(String transId, String otp) {
        return client.threeDsChallenge(transId, otp);
    }

    /**
     * 银行法人列表，对账出文件按法人分。
     *
     * @return 法人
     */
    public List<ChaiBankDtos.BankOrg> orgs() {
        return client.orgs();
    }

    /**
     * 生成银行日终对账文件（重跑覆盖）。
     *
     * @param orgNo 法人号
     * @param date  业务日期
     * @return 文件登记信息
     */
    public ChaiBankDtos.BankReconFile generateReconFile(String orgNo, java.time.LocalDate date) {
        return client.generateReconFile(orgNo, date.toString());
    }

    /**
     * 下载对账文件正文。
     *
     * @param fileNo 文件号
     * @return HDR/DTL/TRL 三段文本
     */
    public String reconFileContent(String fileNo) {
        return client.reconFileContent(fileNo);
    }

    /**
     * 出款提交结果。
     *
     * @param submitted 是否已交给银行
     * @param receiptNo 银行回执号
     * @param status    银行侧状态
     * @param message   说明
     */
    public record PayoutSubmit(boolean submitted, String receiptNo, String status, String message) {

        /** 未启用银行对接时的占位结果。 */
        public static PayoutSubmit skipped() {
            return new PayoutSubmit(false, null, null, "未启用银行对接");
        }
    }
}