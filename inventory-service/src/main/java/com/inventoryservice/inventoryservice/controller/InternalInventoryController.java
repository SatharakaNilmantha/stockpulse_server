package com.inventoryservice.inventoryservice.controller;

import com.inventoryservice.inventoryservice.dto.StockOperationRequest;
import com.inventoryservice.inventoryservice.services.ProductServices;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InternalInventoryController {

    private final ProductServices productServices;
    @PostMapping("/reserve")
    public ResponseEntity<String> reserve(@RequestBody StockOperationRequest req) {
        return ResponseEntity.ok(productServices.reserveStock(req));
    }

    @PostMapping("/release")
    public ResponseEntity<String> release(@RequestBody StockOperationRequest req) {
        return ResponseEntity.ok(productServices.releaseStock(req));
    }

    @PostMapping("/confirm")
    public ResponseEntity<String> confirm(@RequestBody StockOperationRequest req) {
        return ResponseEntity.ok(productServices.confirmStock(req));
    }
}