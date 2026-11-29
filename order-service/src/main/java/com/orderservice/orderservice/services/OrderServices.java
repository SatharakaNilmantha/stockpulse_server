package com.orderservice.orderservice.services;

import com.orderservice.orderservice.dto.OrderDto;

import java.util.List;

public interface OrderServices {
    String addOrder(OrderDto orderDto, Long buyerId);
    List<OrderDto> getMyOrders(Long buyerId);
    List<OrderDto> getAllOrders();
    OrderDto getOrderById(long id, Long userId, boolean isAdmin);
    String cancelOrder(long id, Long buyerId);
    String updateOrderStatus(long id, String newStatus);
}