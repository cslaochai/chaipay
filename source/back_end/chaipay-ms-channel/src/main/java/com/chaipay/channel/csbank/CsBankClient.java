package com.chaipay.channel.csbank;

import com.chaipay.channel.csbank.CsBankDtos.BankAccount;
import com.chaipay.channel.csbank.CsBankDtos.BankAuth;
import com.chaipay.channel.csbank.CsBankDtos.BankPayout;
import com.chaipay.channel.csbank.CsBankDtos.CardAuthCommand;
import com.chaipay.channel.csbank.CsBankDtos.CreditCommand;
import com.chaipay.channel.csbank.CsBankDtos.PayoutCommand;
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
 * CS Bank 报文客户端：只负责「发出去、拆信封、转对象」，不做业务判断。
 *
 * <p>银行返回统一信封 {@code {code,message,data}}，code 非 200 一律抛业务异常 —
 * 不能把"没成功"当成成功往下走。
 */
@Component
public class CsBankClient {

    private final RestClient rest;
    private final ObjectMapper mapper;

    public CsBankClient(@Qualifier("csBankRestClient") RestClient rest, ObjectMapper mapper) {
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