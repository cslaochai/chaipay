package com.corridor.dispute;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DisputeRepository extends JpaRepository<Dispute, Long> {

    Optional<Dispute> findByDisputeNo(String disputeNo);

    List<Dispute> findByIntentNoOrderByIdAsc(String intentNo);

    List<Dispute> findAllByOrderByIdDesc();
}
