package com.inventoryservice.inventoryservice.controller;

import com.inventoryservice.inventoryservice.entity.StockMovement;
import com.inventoryservice.inventoryservice.dto.ProductDto;
import com.inventoryservice.inventoryservice.dto.StockAdjustRequest;
import com.inventoryservice.inventoryservice.services.ProductServices;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductServices productServices;

    // Helper to get User ID from JWT (assuming your filter sets it as credentials)
    private Long getCurrentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getCredentials();
    }



    @PostMapping(value = "/save" , consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<String> createProduct(@ModelAttribute ProductDto dto, @RequestParam(value = "image", required = false) MultipartFile image) {
        String savedProductResponse = productServices.createProduct(dto, image, getCurrentUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(savedProductResponse);
    }


    @GetMapping("/all")
    public ResponseEntity<List<ProductDto>> getAll() {
        return ResponseEntity.ok(productServices.getAllProducts());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(productServices.getProductById(id));
    }

    @GetMapping("/sku/{sku}")
    public ResponseEntity<ProductDto> getBySku(@PathVariable String sku) {
        return ResponseEntity.ok(productServices.getProductBySku(sku));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<ProductDto> update(@PathVariable Long id, @RequestBody ProductDto dto) {
        return ResponseEntity.ok(productServices.updateProduct(id, dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> delete(@PathVariable Long id) {
        return ResponseEntity.ok(productServices.softDeleteProduct(id));
    }

    @PatchMapping("/{id}/stock")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<String> adjustStock(@PathVariable Long id, @RequestBody StockAdjustRequest req) {
        return ResponseEntity.ok(productServices.adjustStockManually(id, req, getCurrentUserId()));
    }

    @GetMapping("/{id}/movements")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<StockMovement>> getMovements(@PathVariable Long id) {
        return ResponseEntity.ok(productServices.getMovements(id));
    }
}