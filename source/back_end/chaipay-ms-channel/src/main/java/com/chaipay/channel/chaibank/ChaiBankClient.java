package com.chaipay.channel.chaibank;

import com.chaipay.channel.chaibank.ChaiBankDtos.BankAccount;
import com.chaipay.channel.chaibank.ChaiBankDtos.BankAuth;
import com.chaipay.channel.chaibank.ChaiBankDtos.BankPayout;
import com.chaipay.channel.chaibank.ChaiBankDtos.CardAuthCommand;
import com.chaipay.channel.chaibank.ChaiBankDtos.CreditCommand;
import com.chaipay.channel.chaibank.ChaiBankDtos.PayoutCommand;
import com.chaipay.common.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;

/**
 * ChaiBank 报文客户端：只负责「发出去、拆信封、转对象」，不做业务判断。
 *
 * <p>银行返回统一信封 {@code {code,message,data}}，code 非 200 一律抛业务异常 —
 * 不能把"没成功"当成成功往下走。
 */
@Component
public class ChaiBankClient {

    private final RestClient rest;
    private final ObjectMapper mapper;

    public ChaiBankClient(@Qualifier("chaiBankRestClient") RestClient rest, ObjectMapper mapper) {
        this.rest = rest;
        this.mapper = mapper;
    }

    /**
     * 账户列表。
     *
     * @return 账户
     */
    public List<BankAccount> accounts() {
        JsonNode data = call(rest.get().uri("/api/bank/accounts"), "查询银行账户");
        List<BankAccount> list = new ArrayList<>();
        for (JsonNode node : data) {
            list.add(convert(node, BankAccount.class));
        }
        return list;
    }

    /**
     * 单账户。
     *
     * @param accountNo 账号
     * @return 账户
     */
    public BankAccount account(String accountNo) {
        return convert(call(rest.get().uri("/api/bank/accounts/{no}", accountNo), "查询银行账户"), BankAccount.class);
    }

    /**
     * 清算入账：净额进备付金户，按 refNo 幂等。
     *
     * @param command 入账指令
     * @return 入账后的账户
     */
    public BankAccount credit(CreditCommand command) {
        return convert(call(rest.post().uri("/api/bank/settle/credit")
                .contentType(MediaType.APPLICATION_JSON).body(command), "银行清算入账"), BankAccount.class);
    }

    /**
     * 提交出款。
     *
     * @param command 出款指令
     * @return 出款单
     */
    public BankPayout submitPayout(PayoutCommand command) {
        return convert(call(rest.post().uri("/api/bank/payouts")
                .contentType(MediaType.APPLICATION_JSON).body(command), "提交银行出款"), BankPayout.class);
    }

    /**
     * 查询出款进度。
     *
     * @param payoutNo 指令号
     * @return 出款单
     */
    public BankPayout payout(String payoutNo) {
        return convert(call(rest.get().uri("/api/bank/payouts/{no}", payoutNo), "查询银行出款"), BankPayout.class);
    }

    /**
     * 发卡行授权。
     *
     * @param command 授权请求
     * @return 授权应答
     */
    public BankAuth authorize(CardAuthCommand command) {
        return convert(call(rest.post().uri("/api/bank/cards/authorize")
                .contentType(MediaType.APPLICATION_JSON).body(command), "银行卡授权"), BankAuth.class);
    }

    /**
     * 发卡行预授权：只冻结额度，等请款才扣款。
     *
     * @param command 授权请求
     * @return 授权应答
     */
    public BankAuth preAuthorize(CardAuthCommand command) {
        return convert(call(rest.post().uri("/api/bank/cards/pre-auth")
                .contentType(MediaType.APPLICATION_JSON).body(command), "银行卡预授权"), BankAuth.class);
    }

    /**
     * 3DS 挑战结果回填。
     *
     * @param authNo  授权号
     * @param approve 是否通过
     * @return 授权应答
     */
    public BankAuth challenge(String authNo, boolean approve) {
        return convert(call(rest.post().uri("/api/bank/cards/auth/{no}/challenge?approve={ok}", authNo, approve),
                "银行 3DS 挑战"), BankAuth.class);
    }

    /**
     * 3DS2 发起认证（AReq）。
     *
     * @param authNo        授权号
     * @param deviceChannel 01 App / 02 Browser / 03 3RI
     * @return 会话
     */
    public ChaiBankDtos.ThreeDsSession threeDsStart(String authNo, String deviceChannel) {
        String ch = deviceChannel == null || deviceChannel.isBlank() ? "02" : deviceChannel;
        return convert(call(rest.post().uri("/api/bank/3ds/authenticate?authNo={no}&deviceChannel={ch}", authNo, ch),
                "银行 3DS2 认证"), ChaiBankDtos.ThreeDsSession.class);
    }

    /**
     * 3DS2 提交挑战码（CReq）。
     *
     * @param transId 3DSServerTransID
     * @param otp     短信验证码
     * @return 会话
     */
    public ChaiBankDtos.ThreeDsSession threeDsChallenge(String transId, String otp) {
        return convert(call(rest.post().uri("/api/bank/3ds/challenge?transId={no}&otp={otp}", transId, otp),
                "银行 3DS2 挑战"), ChaiBankDtos.ThreeDsSession.class);
    }

    /**
     * 请款确认：把授权转成实际扣款，部分请款时传金额。
     *
     * @param authNo      授权流水号
     * @param amountMinor 请款金额（分），null 表示按授权全额请款
     * @return 授权应答
     */
    public BankAuth capture(String authNo, Long amountMinor) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        if (amountMinor != null) {
            body.put("amountMinor", amountMinor);
        }
        return convert(call(rest.post().uri("/api/bank/cards/auth/{no}/capture", authNo)
                .contentType(MediaType.APPLICATION_JSON).body(body), "银行卡请款"), BankAuth.class);
    }

    /**
     * 撤销授权：释放未请款的冻结额度，不产生资金流动。
     *
     * @param authNo 授权流水号
     * @return 授权应答
     */
    public BankAuth voidAuth(String authNo) {
        return convert(call(rest.post().uri("/api/bank/cards/auth/{no}/void", authNo)
                .contentType(MediaType.APPLICATION_JSON).body(java.util.Map.of()), "银行卡撤销"), BankAuth.class);
    }

    /**
     * 银行法人列表，对账按法人出文件。
     *
     * @return 法人
     */
    public List<com.chaipay.channel.chaibank.ChaiBankDtos.BankOrg> orgs() {
        JsonNode data = call(rest.get().uri("/api/bank/orgs"), "查询银行法人");
        List<com.chaipay.channel.chaibank.ChaiBankDtos.BankOrg> list = new ArrayList<>();
        for (JsonNode node : data) {
            list.add(convert(node, com.chaipay.channel.chaibank.ChaiBankDtos.BankOrg.class));
        }
        return list;
    }

    /**
     * 生成（重跑覆盖）某法人某日对账文件。
     *
     * @param orgNo 法人号
     * @param date  业务日期 yyyy-MM-dd
     * @return 文件登记信息
     */
    public com.chaipay.channel.chaibank.ChaiBankDtos.BankReconFile generateReconFile(String orgNo, String date) {
        return convert(call(rest.post().uri("/api/bank/recon-files/generate?orgNo={org}&date={date}", orgNo, date),
                "生成银行对账文件"), com.chaipay.channel.chaibank.ChaiBankDtos.BankReconFile.class);
    }

    /**
     * 下载对账文件正文，返回原始文本不走信封。
     *
     * @param fileNo 文件号
     * @return 文件正文
     */
    public String reconFileContent(String fileNo) {
        try {
            String body = rest.get().uri("/api/bank/recon-files/{no}/download", fileNo)
                    .retrieve().body(String.class);
            if (body == null || body.isBlank()) {
                throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "下载银行对账文件失败：返回为空");
            }
            return body;
        } catch (RestClientException e) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "下载银行对账文件失败（银行不可达）：" + e.getMessage());
        }
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 发请求并拆信封，返回 data 节点。
     */
    private JsonNode call(RestClient.RequestHeadersSpec<?> spec, String action) {
        JsonNode body;
        try {
            body = spec.retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, action + "失败（银行不可达）：" + e.getMessage());
        }
        if (body == null) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, action + "失败：银行返回空响应");
        }
        int code = body.path("code").asInt(-1);
        if (code != 200) {
            throw new BizException(HttpStatus.BAD_REQUEST,
                    action + "被银行拒绝：" + body.path("message").asText("未知原因"));
        }
        JsonNode data = body.path("data");
        return data.isMissingNode() ? mapper.createObjectNode() : data;
    }

    /** 节点转对象，字段对不上直接抛，避免半截数据往下流。 */
    private <T> T convert(JsonNode node, Class<T> type) {
        try {
            return mapper.treeToValue(node, type);
        } catch (Exception e) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "银行报文解析失败：" + e.getMessage());
        }
    }
}