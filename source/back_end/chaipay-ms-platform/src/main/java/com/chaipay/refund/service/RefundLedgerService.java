package com.chaipay.refund.service;

import com.chaipay.common.base.DateWindow;
import com.chaipay.common.base.PageResult;
import com.chaipay.refund.dto.RefundLedgerQuery;
import com.chaipay.refund.repository.RefundLedgerRepository;
import com.chaipay.refund.vo.RefundLedgerRow;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 退款台账查询：一张视图，两个来源，时间窗由服务端收口。
 *
 * <p>台账只读。退款从哪里发起、谁批的，交易详情里有入口和留痕；
 * 这页的职责是把「退了多少、退给谁、依据是什么、商户自己退的还是平台代客退的」摆在一条时间线上。
 */
@Service
public class RefundLedgerService {

    private final RefundLedgerRepository ledger;

    public RefundLedgerService(RefundLedgerRepository ledger) {
        this.ledger = ledger;
    }

    /**
     * 台账分页。
     *
     * @param query 时间窗、商户号、单号、状态、来源与页码
     * @return 分页结果
     */
    public PageResult<RefundLedgerRow> page(RefundLedgerQuery query) {
        DateWindow window = DateWindow.of(query.getFrom(), query.getTo());
        DateWindow.requireShallow(query.getPageNum(), query.getPageSize());

        String merchantNo = trimToNull(query.getMerchantNo());
        String refundNo = trimToNull(query.getRefundNo());
        String intentNo = trimToNull(query.getIntentNo());
        String status = trimToNull(query.getStatus());
        String source = trimToNull(query.getSource());

        long total = ledger.count(window.start(), window.end(), merchantNo, refundNo, intentNo, status, source);
        int pageSize = query.getPageSize();
        long offset = (long) (query.getPageNum() - 1) * pageSize;
        List<RefundLedgerRow> rows = offset >= total
                ? List.of()
                : ledger.findPage(window.start(), window.end(), merchantNo, refundNo, intentNo, status, source,
                        offset, pageSize);
        int pages = (int) ((total + pageSize - 1) / pageSize);
        return new PageResult<>(rows, total, query.getPageNum(), pageSize, pages);
    }

    /**
     * 页头汇总，条件与列表一致（不含分页）。
     *
     * @param query 时间窗与过滤条件
     * @return total / succeeded / pending / failed
     */
    public Map<String, Object> summary(RefundLedgerQuery query) {
        DateWindow window = DateWindow.of(query.getFrom(), query.getTo());
        return ledger.summary(window.start(), window.end(), trimToNull(query.getMerchantNo()),
                trimToNull(query.getRefundNo()), trimToNull(query.getIntentNo()),
                trimToNull(query.getStatus()), trimToNull(query.getSource()));
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
