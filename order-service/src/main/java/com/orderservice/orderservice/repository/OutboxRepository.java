package com.orderservice.orderservice.repository;


import com.orderservice.orderservice.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {
    List<OutboxEvent> findByStatus(OutboxEvent.OutboxStatus status);

    // oldest first, so events are published in the order they happened
    List<OutboxEvent> findByStatusOrderByIdAsc(OutboxEvent.OutboxStatus status);
}