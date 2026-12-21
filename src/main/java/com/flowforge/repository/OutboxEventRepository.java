package com.flowforge.repository;

import com.flowforge.entity.OutboxEvent;
import com.flowforge.enums.OutboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
    List<OutboxEvent> findByStatusAndCreatedAtBeforeOrderByIdAsc(OutboxStatus status, LocalDateTime before, Pageable pageable);
}
