package com.corridor.recon;

import com.corridor.common.Enums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReconRecordRepository extends JpaRepository<ReconRecord, Long> {

    List<ReconRecord> findByReconDateOrderByIdAsc(LocalDate reconDate);

    List<ReconRecord> findAllByOrderByIdDesc();

    List<ReconRecord> findByStatusOrderByIdDesc(Enums.ReconStatus status);

    Optional<ReconRecord> findByReconId(String reconId);

    long countByStatusNotIn(List<Enums.ReconStatus> statuses);

    void deleteByReconDate(LocalDate reconDate);
}
