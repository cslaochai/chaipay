package com.chaipay.open.repository;

import com.chaipay.open.entity.ChaipayNotifyTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChaipayNotifyTaskRepository extends JpaRepository<ChaipayNotifyTask, Long> {

    List<ChaipayNotifyTask> findByStateOrderByNextRetryAtAsc(String state);

    List<ChaipayNotifyTask> findAllByOrderByIdDesc();
}
