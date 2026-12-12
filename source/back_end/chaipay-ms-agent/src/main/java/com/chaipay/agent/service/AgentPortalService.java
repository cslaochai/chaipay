package com.chaipay.agent.service;

import com.chaipay.agent.entity.Agent;
import com.chaipay.agent.entity.AgentCommission;
import com.chaipay.agent.entity.AgentMerchantRel;
import com.chaipay.agent.entity.AgentSettle;
import com.chaipay.agent.entity.AgentWallet;
import com.chaipay.agent.entity.AgentWalletTxn;
import com.chaipay.agent.repository.AgentCommissionRepository;
import com.chaipay.agent.repository.AgentMerchantRelRepository;
import com.chaipay.agent.repository.AgentRepository;
import com.chaipay.agent.repository.AgentSettleRepository;
import com.chaipay.agent.repository.AgentWalletRepository;
import com.chaipay.agent.repository.AgentWalletTxnRepository;
import com.chaipay.common.enums.Enums;
import com.chaipay.common.exception.BizException;
import com.chaipay.merchant.entity.Merchant;
import com.chaipay.merchant.repository.MerchantRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 代理自助控制台的服务层。
 *
 * <p>只读，且所有查询都以传入的 agentNo 为起点——这个值由控制器从登录态取，
 * 服务层不做二次校验，也不接受外部传进来的代理号。
 *
 * <p>对商户数据只取名称、地区、状态三项。费率、保证金比例、账户余额、结算卡一律不出这一层：
 * 代理的诉求是「我发展了多少商户、给我分多少钱」，不是替商户管账。
 */
@Service
public class AgentPortalService {

    private final AgentRepository agents;
    private final AgentMerchantRelRepository rels;
    private final AgentCommissionRepository commissions;
    private final AgentWalletRepository wallets;
    private final AgentWalletTxnRepository walletTxns;
    private final AgentSettleRepository settles;
    private final MerchantRepository merchants;

    public AgentPortalService(AgentRepository agents,
                              AgentMerchantRelRepository rels,
                              AgentCommissionRepository commissions,
                              AgentWalletRepository wallets,
                              AgentWalletTxnRepository walletTxns,
                              AgentSettleRepository settles,
                              MerchantRepository merchants) {
        this.agents = agents;
        this.rels = rels;
        this.commissions = commissions;
        this.wallets = wallets;
        this.walletTxns = walletTxns;
        this.settles = settles;
        this.merchants = merchants;
    }

    /**
     * 代理档案：主体信息 + 钱包概况，进控制台第一屏要能看到的东西。
     *
     * @param agentNo 代理号
     * @return 档案
     */
    public Profile profile(String agentNo) {
        Agent agent = requireAgent(agentNo);
        return new Profile(agent.getAgentNo(), agent.getAgentName(), agent.getAgentType().name(),
                agent.getParentNo(), agent.getLevelNo(), agent.getStatus().name(),
                agent.getCreatedAt(), wallet(agentNo));
    }

    /**
     * 代理总览：名下商户数、分佣累计、待结算与可用余额。
     *
     * <p>三个金额用三条聚合 SQL 得出，不把流水捞回内存加。
     *
     * @param agentNo 代理号
     * @return 总览
     */
    public Overview overview(String agentNo) {
        requireAgent(agentNo);
        long merchantCount = rels.findActiveByAgentNo(agentNo).size();
        long total = commissions.sumByStatus(agentNo, Enums.AgentCommissionStatus.PENDING)
                + commissions.sumByStatus(agentNo, Enums.AgentCommissionStatus.SETTLED);
        AgentWallet wallet = wallets.findByAgentNo(agentNo).orElse(null);
        return new Overview(merchantCount, total,
                commissions.sumByStatus(agentNo, Enums.AgentCommissionStatus.SETTLED),
                commissions.sumByStatus(agentNo, Enums.AgentCommissionStatus.PENDING),
                wallet == null ? 0L : wallet.getAvailableMinor(),
                wallet == null ? 0L : wallet.getFrozenMinor());
    }

    /**
     * 名下商户：只回显识别信息与状态，不回显费率与资金字段。
     *
     * @param agentNo 代理号
     * @return 商户摘要列表
     */
    public List<MerchantView> merchantViews(String agentNo) {
        requireAgent(agentNo);
        List<AgentMerchantRel> active = rels.findActiveByAgentNo(agentNo);
        if (active.isEmpty()) {
            return List.of();
        }
        Map<String, Merchant> byNo = merchants.findAllByMerchantNoIn(
                        active.stream().map(AgentMerchantRel::getMerchantNo).toList())
                .stream().collect(Collectors.toMap(Merchant::getMerchantNo, Function.identity(), (a, b) -> a));
        return active.stream()
                .map(rel -> {
                    Merchant m = byNo.get(rel.getMerchantNo());
                    return new MerchantView(rel.getMerchantNo(),
                            m == null ? null : m.getName(),
                            m == null ? null : m.getCountry(),
                            m == null ? null : m.getStatus().name(),
                            rel.getBindAt());
                })
                .toList();
    }

    /**
     * 分佣流水。
     *
     * @param agentNo 代理号
     * @param status  状态过滤，可空
     * @param limit   返回条数
     * @return 分佣流水，带商户名称
     */
    public List<CommissionView> commissionViews(String agentNo, Enums.AgentCommissionStatus status, int limit) {
        requireAgent(agentNo);
        List<AgentCommission> rows = commissions.findRecent(agentNo, status, limit);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, String> names = merchantNames(rows.stream().map(AgentCommission::getMerchantNo).toList());
        return rows.stream()
                .map(c -> new CommissionView(c.getCommissionNo(), c.getMerchantNo(),
                        names.get(c.getMerchantNo()), c.getBizDate(), c.getBaseMinor(),
                        c.getCommissionMinor(), c.getCurrency(), c.getStatus().name()))
                .toList();
    }

    /**
     * 钱包余额。
     *
     * @param agentNo 代理号
     * @return 钱包；未开户返回全零，不抛 404——新代理还没产生分佣是正常状态
     */
    public WalletView wallet(String agentNo) {
        return wallets.findByAgentNo(agentNo)
                .map(w -> new WalletView(w.getBalanceMinor(), w.getFrozenMinor(),
                        w.getAvailableMinor(), w.getUpdatedAt()))
                .orElseGet(() -> new WalletView(0L, 0L, 0L, null));
    }

    /**
     * 钱包动账流水。
     *
     * @param agentNo 代理号
     * @param limit   返回条数
     * @return 流水
     */
    public List<AgentWalletTxn> walletTxnList(String agentNo, int limit) {
        requireAgent(agentNo);
        return walletTxns.findRecent(agentNo, limit);
    }

    /**
     * 代理结算单。
     *
     * @param agentNo 代理号
     * @param limit   返回条数
     * @return 结算单
     */
    public List<AgentSettle> settleList(String agentNo, int limit) {
        requireAgent(agentNo);
        return settles.findRecent(agentNo, limit);
    }

    /**
     * 取代理主体，不存在按 404 处理。
     */
    private Agent requireAgent(String agentNo) {
        return agents.findByAgentNo(agentNo)
                .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "代理主体不存在"));
    }

    /**
     * 批量取商户名称，避免逐条回查。
     */
    private Map<String, String> merchantNames(Collection<String> merchantNos) {
        if (merchantNos.isEmpty()) {
            return Map.of();
        }
        return merchants.findAllByMerchantNoIn(merchantNos).stream()
                .collect(Collectors.toMap(Merchant::getMerchantNo, Merchant::getName, (a, b) -> a));
    }

    /** 代理档案。 */
    public record Profile(String agentNo, String agentName, String agentType, String parentNo,
                          int levelNo, String status, LocalDateTime createdAt, WalletView wallet) {
    }

    /** 代理总览，金额单位为分。 */
    public record Overview(long merchantCount, long commissionTotalMinor, long settledMinor,
                           long pendingMinor, long availableMinor, long frozenMinor) {
    }

    /** 名下商户摘要，刻意不含费率与资金字段。 */
    public record MerchantView(String merchantNo, String name, String country, String status,
                               LocalDateTime bindAt) {
    }

    /** 分佣流水视图。 */
    public record CommissionView(String commissionNo, String merchantNo, String merchantName,
                                 java.time.LocalDate bizDate, long baseMinor, long commissionMinor,
                                 String currency, String status) {
    }

    /** 钱包视图，金额单位为分。 */
    public record WalletView(long balanceMinor, long frozenMinor, long availableMinor,
                             LocalDateTime updatedAt) {
    }
}
