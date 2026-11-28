package com.inventoryservice.inventoryservice.controller;


import com.inventoryservice.inventoryservice.services.ProductServices;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductImageController {

    private final ProductServices productServices;

    // Upload or replace product image
    @PostMapping("/{id}/image")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<String> uploadProductImage(
            @PathVariable Long id,
            @RequestParam("image") MultipartFile image) {

        String imageUrl =
                productServices.updateProductImage(id, image);

        return ResponseEntity.ok(imageUrl);
    }

    // Delete product image
    @DeleteMapping("/{id}/image")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<String> deleteProductImage(@PathVariable Long id) {

        productServices.deleteProductImage(id);

        return ResponseEntity.ok("Product image deleted successfully");
    }
}
