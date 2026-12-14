package com.chaipay.channel.adapter;

import com.chaipay.channel.chaibank.ChaiBankClient;
import com.chaipay.channel.chaibank.ChaiBankDtos;
import com.chaipay.channel.entity.Channel;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * ChaiBank 卡收单适配器：把平台的授权请求翻译成发卡行报文，再把发卡行结果收敛成
 * 成功 / 拒绝 / 超时未知 / 需 3DS 四种状态。
 *
 * <p>两类通道共用一套实现，由通道编码区分：{@code CHAIBANK_CN} 走境内法人，
 * {@code CHAIBANK_OS} 走境外法人。到底哪家法人受理，最终由卡 BIN 决定——
 * 收单方按 BIN 段路由，不能自己指定发卡行。
 *
 * <p>3DS 的处理是本适配器的关键：真实发卡行一笔交易只有一个授权号，
 * 3DS 挑战不能靠「再发一次授权」完成，必须拿原来的 authNo 去回填挑战结果，
 * 所以这里把 {@code authNo|transId} 作为 3DS 引用串存进尝试记录。
 */
@Component
public class ChaiBankCardAdapter implements ChannelAdapter {

    private static final Logger log = LoggerFactory.getLogger(ChaiBankCardAdapter.class);

    /** 通道编码前缀：CHAIBANK_CN / CHAIBANK_OS 都归本适配器。 */
    private static final String CODE_PREFIX = "CHAIBANK";

    private final ChaiBankClient client;

    public ChaiBankCardAdapter(ChaiBankClient client) {
        this.client = client;
    }

    /** 只有 CHAIBANK 开头的卡收单通道由本适配器处理。 */
    @Override
    public boolean supports(Channel channel) {
        return channel.getType() == Enums.ChannelType.CARD_ACQUIRER
                && channel.getCode() != null && channel.getCode().startsWith(CODE_PREFIX);
    }

    /**
     * 发起授权。发卡行返回 THREE_DS 时立刻补一次 3DS 认证（AReq）：
     * 低风险直接 frictionless 通过并批准，高风险才把挑战交给收银台。
     */
    @Override
    public ChannelResponse authorize(Channel channel, ChannelRequest request) {
        log.info("chaibank adapter authorize channel={} attempt={} cardBin={} amount={}", channel.getCode(), request.attemptNo(), request.cardBin(), request.amountMinor());
        if (request.cardNo() == null || request.cardNo().isBlank()) {
            return ChannelResponse.declined("14", "卡支付缺少卡号");
        }
        ChaiBankDtos.BankAuth auth;
        try {
            auth = client.authorize(new ChaiBankDtos.CardAuthCommand(
                    request.attemptNo(), request.cardNo().replaceAll("\\s", ""), request.amountMinor(),
                    request.currency(), request.merchantName(), "5411",
                    request.ecom() ? "ECOM" : "POS"));
        } catch (BizException e) {
            return translateFailure(e);
        }

        if ("APPROVED".equals(auth.result())) {
            return ChannelResponse.approved(auth.authNo());
        }
        if (!"THREE_DS".equals(auth.result())) {
            return ChannelResponse.declined(auth.responseCode(),
                    "发卡行拒绝：" + auth.responseCode() + " " + auth.responseMsg());
        }

        // 需要 3DS：先发 AReq。金额低于挑战门槛时发卡行直接免验放行
        ChaiBankDtos.ThreeDsSession session;
        try {
            session = client.threeDsStart(auth.authNo(), "02");
        } catch (BizException e) {
            return translateFailure(e);
        }
        if ("AUTHENTICATED".equals(session.status())) {
            log.info("chaibank 3ds frictionless auth={} eci={}", auth.authNo(), session.eci());
            return ChannelResponse.approved(auth.authNo());
        }
        return ChannelResponse.threeDs(auth.authNo() + "|" + session.transId());
    }

    /** 银行侧的 3DS 挑战支持口令回填，收银台提交 OTP 后走到这里。 */
    @Override
    public boolean supports3dsCompletion() {
        return true;
    }

    /**
     * 提交挑战口令：先让银行 ACS 校验口令，再由发卡行把授权结果从 THREE_DS 推到最终态。
     */
    @Override
    public ChannelResponse complete3ds(Channel channel, ChannelRequest request, String threeDsRef, String otp) {
        if (threeDsRef == null || !threeDsRef.contains("|")) {
            return ChannelResponse.declined("3DS_REF_INVALID", "3DS 引用串缺失，无法回填挑战结果");
        }
        String[] parts = threeDsRef.split("\\|", 2);
        String authNo = parts[0];
        String transId = parts[1];
        ChaiBankDtos.ThreeDsSession session;
        try {
            session = client.threeDsChallenge(transId, otp);
        } catch (BizException e) {
            return ChannelResponse.declined("3DS_ERROR", "3DS 挑战提交失败：" + e.getMessage());
        }
        if (!"AUTHENTICATED".equals(session.challengeResult())) {
            return ChannelResponse.declined("3DS_FAILED",
                    "3DS 认证失败，ECI=" + session.eci() + "，发卡行已拒绝");
        }
        log.info("chaibank 3ds passed auth={} trans={} eci={}", authNo, transId, session.eci());
        return ChannelResponse.approved(authNo);
    }

    /**
     * 银行不可达 / 空响应一律按「结果未知」处理，不能当拒绝——
     * 真实链路上这笔可能已经扣了款，必须靠查询或对账收敛。
     */
    private ChannelResponse translateFailure(BizException e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        if (msg.contains("不可达") || msg.contains("空响应") || msg.contains("超时")) {
            return ChannelResponse.timeout("银行不可达，授权结果未知：" + msg);
        }
        return ChannelResponse.declined("96", "银行报文异常：" + msg);
    }

    /** 适配器标识。 */
    @Override
    public ChannelAdapterMeta meta() {
        return new ChannelAdapterMeta("chaibank-card-acquirer", "3DS2.2", false);
    }
}