package com.orderservice.orderservice.services;

import com.orderservice.orderservice.dto.ProductDto;
import com.orderservice.orderservice.dto.StockAdjustRequest;
import com.orderservice.orderservice.dto.StockOperationRequest;
import com.orderservice.orderservice.entity.StockMovement;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProductServices {
    public String createProduct(ProductDto dto, MultipartFile image, Long userId);

    public List<ProductDto> getAllProducts();

    public ProductDto getProductById(Long id);

    public ProductDto getProductBySku(String sku);

    public ProductDto updateProduct(Long id, ProductDto dto);

    public String softDeleteProduct(Long id);

    String updateProductImage(Long id, MultipartFile image);

    void deleteProductImage(Long id);

    public String adjustStockManually(Long id, StockAdjustRequest req, Long userId);

    public String reserveStock(StockOperationRequest req);

    public String releaseStock(StockOperationRequest req);

    public String confirmStock(StockOperationRequest req);

    public List<StockMovement> getMovements(Long productId);


}
