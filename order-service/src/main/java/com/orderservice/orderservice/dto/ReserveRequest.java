package com.orderservice.orderservice.dto;


import lombok.Data;
import java.util.List;

@Data
public class ReserveRequest {
    private String orderId;
    private List<Item> items;

    @Data
    public static class Item {
        private Long productId;
        private Integer quantity;
    }
}