package com.inventoryservice.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockOperationRequest {
    private String orderId;   // order number (e.g. "ORD-20261129-3971"), used as the movement reference
    private Long productId;
    private Integer quantity;
    private Long performedBy; // The userId of the buyer
}