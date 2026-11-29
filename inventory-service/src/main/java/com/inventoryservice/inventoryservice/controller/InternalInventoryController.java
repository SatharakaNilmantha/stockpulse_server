package com.inventoryservice.inventoryservice.controller;

import com.inventoryservice.inventoryservice.dto.StockBatchRequest;
import com.inventoryservice.inventoryservice.services.ProductServices;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Called by order-service (through the gateway) to reserve / release / confirm stock for a whole order.
 * Body: { "orderId": "ORD-...", "items": [ { "productId": 1, "quantity": 2 } ] }
 * performedBy comes from the X-User-Id header that the gateway adds.
 */
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InternalInventoryController {

    private final ProductServices productServices;

    @PostMapping("/reserve")
    public ResponseEntity<String> reserve(@RequestBody StockBatchRequest req,
                                          @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        return ResponseEntity.ok(productServices.reserveBatch(req, userId));
    }

    @PostMapping("/release")
    public ResponseEntity<String> release(@RequestBody StockBatchRequest req,
                                          @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        return ResponseEntity.ok(productServices.releaseBatch(req, userId));
    }

    @PostMapping("/confirm")
    public ResponseEntity<String> confirm(@RequestBody StockBatchRequest req,
                                          @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        return ResponseEntity.ok(productServices.confirmBatch(req, userId));
    }
}
