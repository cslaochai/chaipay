package com.chaipay.settlement.repository;

import com.chaipay.common.enums.Enums;
import com.chaipay.settlement.entity.ReconRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
/**
 * 对账记录仓储：按日期与结果查询，差错单单独筛出待处理。
 */

public interface ReconRecordRepository extends JpaRepository<ReconRecord, Long> {

    List<ReconRecord> findByReconDateOrderByIdAsc(LocalDate reconDate);

    List<ReconRecord> findAllByOrderByIdDesc();

    List<ReconRecord> findByStatusOrderByIdDesc(Enums.ReconStatus status);

    Optional<ReconRecord> findByReconId(String reconId);

    long countByStatusNotIn(List<Enums.ReconStatus> statuses);

    void deleteByReconDate(LocalDate reconDate);
}
