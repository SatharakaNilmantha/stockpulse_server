package com.inventoryservice.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockAdjustRequest {
    private String movementType; // "IN", "OUT", or "ADJUST"
    private Integer quantity;
    private String notes;
}