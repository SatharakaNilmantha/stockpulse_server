package com.orderservice.orderservice.controller;

import com.orderservice.orderservice.dto.OrderDto;
import com.orderservice.orderservice.services.OrderServices;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    @Autowired
    private OrderServices orderServices;

    private Long getCurrentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getCredentials();
    }

    private boolean isAdmin() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities()
                .stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    @PostMapping("/addOrder")
    @PreAuthorize("hasRole('BUYER')")
    public ResponseEntity<String> placeOrder(@RequestBody OrderDto orderDto) {
        return ResponseEntity.ok(orderServices.addOrder(orderDto, getCurrentUserId()));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('BUYER')")
    public ResponseEntity<List<OrderDto>> getMyOrders() {
        return ResponseEntity.ok(orderServices.getMyOrders(getCurrentUserId()));
    }

    @GetMapping
    @PreAuthorize("hasRole('MANAGER') or hasRole('ADMIN')")
    public ResponseEntity<List<OrderDto>> getAllOrders() {
        return ResponseEntity.ok(orderServices.getAllOrders());
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderDto> getOrderById(@PathVariable long id) {
        return ResponseEntity.ok(orderServices.getOrderById(id, getCurrentUserId(), isAdmin()));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('BUYER')")
    public ResponseEntity<String> cancelOrder(@PathVariable long id) {
        return ResponseEntity.ok(orderServices.cancelOrder(id, getCurrentUserId()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('MANAGER') or hasRole('ADMIN')")
    public ResponseEntity<String> updateStatus(@PathVariable long id, @RequestParam String status) {
        return ResponseEntity.ok(orderServices.updateOrderStatus(id, status));
    }
}