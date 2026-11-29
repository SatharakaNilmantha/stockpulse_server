package com.inventoryservice.inventoryservice.dto;

import lombok.Data;

import java.util.List;

/**
 * Request sent by order-service for reserve / release / confirm.
 * Same shape as order-service's ReserveRequest: one order number + a list of items.
 */
@Data
public class StockBatchRequest {
    private String orderId;          // order number, e.g. "ORD-20261129-3971"
    private List<Item> items;

    @Data
    public static class Item {
        private Long productId;
        private Integer quantity;
    }
}
