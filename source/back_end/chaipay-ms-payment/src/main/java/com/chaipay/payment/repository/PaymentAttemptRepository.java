package com.chaipay.payment.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.payment.entity.PaymentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 渠道尝试仓储：按 intent 查链路、按状态取待处理记录。
 */
public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

    List<PaymentAttempt> findByIntentNoOrderByIdAsc(String intentNo);

    Optional<PaymentAttempt> findByAttemptNo(String attemptNo);

    List<PaymentAttempt> findAllByOrderByIdDesc();

    /** 取某状态的全部尝试，用于补偿与统计。 */
    List<PaymentAttempt> findByStatusOrderByIdAsc(com.chaipay.common.enums.Enums.AttemptStatus status);

    long countByStatus(com.chaipay.common.enums.Enums.AttemptStatus status);

    /** 取某状态下尚未结算的尝试，跑批时用。 */
    List<PaymentAttempt> findBySettledFalseAndStatusOrderByIdAsc(com.chaipay.common.enums.Enums.AttemptStatus status);

    /** 按时间窗口取尝试，日报与监控用。 */
    List<PaymentAttempt> findByCreatedAtBetweenOrderByIdAsc(java.time.LocalDateTime from, java.time.LocalDateTime to);

    long countByStatusAndSettledFalse(com.chaipay.common.enums.Enums.AttemptStatus status);

    /** 某状态在时间窗口内的数量：首页「今日待处理」只看当天，不累计历史。 */
    long countByStatusAndCreatedAtAfter(com.chaipay.common.enums.Enums.AttemptStatus status,
                                        java.time.LocalDateTime since);
}
