package com.orderservice.orderservice.repository;


import com.orderservice.orderservice.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.*;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByOrderNumber(String orderNumber);
    List<Order> findByBuyerIdOrderByCreatedAtDesc(Long buyerId);

    @Query(value="SELECT* FROM orders WHERE id=?1 " ,nativeQuery = true)
    Order getOrderById(long id);
}