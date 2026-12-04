package com.inventoryservice.inventoryservice.services.serviceIMP;

import com.inventoryservice.inventoryservice.entity.StockMovement;
import com.inventoryservice.inventoryservice.dto.ProductDto;
import com.inventoryservice.inventoryservice.dto.StockAdjustRequest;
import com.inventoryservice.inventoryservice.dto.StockBatchRequest;
import com.inventoryservice.inventoryservice.dto.StockOperationRequest;
import com.inventoryservice.inventoryservice.entity.Product;
import com.inventoryservice.inventoryservice.exception.NotFoundException;
import com.inventoryservice.inventoryservice.kafka.StockEventPublisher;
import com.inventoryservice.inventoryservice.repository.CategoryRepository;
import com.inventoryservice.inventoryservice.repository.ProductRepository;
import com.inventoryservice.inventoryservice.repository.StockMovementRepository;
import com.inventoryservice.inventoryservice.services.ProductServices;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProductService implements ProductServices {

    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ImageStorageService imageStorageService;
    @Autowired
    private StockMovementRepository movementRepository;
    @Autowired
    private ModelMapper modelMapper;
    @Autowired
    private StockEventPublisher stockEventPublisher;

    // --- CRUD ---

    @Override
    @Transactional
    public String createProduct(ProductDto dto, MultipartFile image, Long userId) {

        if (dto.getCategoryId() == null || !categoryRepository.existsById(dto.getCategoryId())) {
            throw new NotFoundException("Category not found");
        }

        if (dto.getQuantityAvailable() == null || dto.getQuantityAvailable() < 0) {
            throw new RuntimeException("Invalid initial stock quantity");
        }

        if (dto.getPrice() == null || dto.getPrice().signum() < 0) {
            throw new RuntimeException("Invalid product price");
        }

        if (dto.getSku() == null || dto.getSku().isBlank()) {
            throw new RuntimeException("SKU is required");
        }

        if (productRepository.findBySku(dto.getSku()).isPresent()) {
            throw new RuntimeException("SKU already exists");
        }

        Product product = modelMapper.map(dto, Product.class);

        product.setCreatedBy(userId);
        product.setIsActive(true);
        product.setQuantityReserved(0);

        String imageUrl = null;

        try {

            // Upload image if provided
            if (image != null && !image.isEmpty()) {
                imageUrl = imageStorageService.uploadImage(image);
                product.setImageUrl(imageUrl);
            }

            // Save product
            Product saved = productRepository.saveAndFlush(product);

            // Create initial stock movement only when quantity > 0
            if (saved.getQuantityAvailable() > 0) {
                logMovement(
                        saved.getId(),
                        StockMovement.MovementType.IN,
                        saved.getQuantityAvailable(),
                        "INITIAL",
                        userId,
                        "Initial stock"
                );
            }
            modelMapper.map(saved, ProductDto.class);

            return "Product created successfully with ID: " + saved.getId();

        } catch (RuntimeException e) {

            // Clean up uploaded image if database operation fails
            if (imageUrl != null) {
                try {
                    imageStorageService.deleteImage(imageUrl);
                } catch (RuntimeException cleanupError) {
                    e.addSuppressed(cleanupError);
                }
            }

            throw e;
        }
    }

    @Override
    public List<ProductDto> getAllProducts() {
        return productRepository.findAll().stream()
                .filter(Product::getIsActive)
                .map(p -> modelMapper.map(p, ProductDto.class))
                .collect(Collectors.toList());
    }
    @Override
    public ProductDto getProductById(Long id) {
        Product product = productRepository.getProductById(id);

         if (product == null) {
             throw new NotFoundException("Product not found");
         }
        return modelMapper.map(product, ProductDto.class);
    }
    @Override
    public ProductDto getProductBySku(String sku) {
        Product product = productRepository.getProductBySku(sku);

        if (product == null) {
            throw new NotFoundException("Product not found");
        }
        return modelMapper.map(product, ProductDto.class);
    }
    @Override
    public ProductDto updateProduct(Long id, ProductDto productDto) {

        Product product = productRepository.getProductById(id);

        if (product == null) {
            throw new NotFoundException("Product not found");
        }

        product.setName(productDto.getName());
        product.setDescription(productDto.getDescription());
        product.setCategoryId(productDto.getCategoryId());
        product.setPrice(productDto.getPrice());
        product.setLowStockThreshold(productDto.getLowStockThreshold());
        product.setImageUrl(productDto.getImageUrl());

        return modelMapper.map(productRepository.save(product), ProductDto.class);
    }
    @Override
    public String softDeleteProduct(Long id) {
        if (!productRepository.existsById(id)) throw new RuntimeException("Product not found");
        productRepository.softDeleteProduct(id);
        return "Product deactivated successfully";
    }



    @Override
    @Transactional
    public String updateProductImage(Long id, MultipartFile image) {

        Product product = productRepository.getProductById(id);
        if (product == null) {
            throw new NotFoundException("Product not found");
        }
        String newImageUrl = imageStorageService.uploadImage(image);  // Upload new image
        String oldImageUrl = product.getImageUrl();

        try {
            product.setImageUrl(newImageUrl);  // Update database reference
            productRepository.saveAndFlush(product);

        } catch (RuntimeException e) {
            imageStorageService.deleteImage(newImageUrl);  // Remove newly uploaded image if database update fails
            throw e;
        }

        // Remove previous image after successful database update
        if (oldImageUrl != null && !oldImageUrl.isBlank()) {
            try {
                imageStorageService.deleteImage(oldImageUrl);
            } catch (RuntimeException e) {
                System.err.println("Old image cleanup failed: " + e.getMessage());
            }
        }

        return newImageUrl;
    }


    @Override
    @Transactional
    public void deleteProductImage(Long id) {

        Product product = productRepository.getProductById(id);
        if (product == null) {
            throw new NotFoundException("Product not found");
        }

        String oldImageUrl = product.getImageUrl();

        if (oldImageUrl == null || oldImageUrl.isBlank()) {
            throw new NotFoundException("Product has no image");
        }

        product.setImageUrl(null);
        productRepository.saveAndFlush(product);

        try {
            imageStorageService.deleteImage(oldImageUrl);
        } catch (RuntimeException e) {
            System.err.println("Image cleanup failed: " + e.getMessage());
        }
    }


    // --- MANUAL STOCK ADJUSTMENT (Manager) ---
    @Override
    @Transactional
    public String adjustStockManually(Long id, StockAdjustRequest req, Long userId) {
        Product product = productRepository.getProductById(id);

        if(product == null) {
            throw new NotFoundException("Product not found");
        }

        String type = req.getMovementType().toUpperCase();
        int oldQuantity = product.getQuantityAvailable();
        int newQuantity = oldQuantity;

        if (type.equals("IN")) {
            newQuantity = oldQuantity + req.getQuantity();
            productRepository.addStock(id, req.getQuantity());
        } else if (type.equals("OUT")) {
            if (product.getQuantityAvailable() < req.getQuantity()) {
                throw new RuntimeException("Not enough stock");
            }
            productRepository.deductStock(id, req.getQuantity());
            newQuantity = oldQuantity - req.getQuantity();
        } else if (type.equals("ADJUST")) {
            productRepository.adjustStock(id, req.getQuantity());
            newQuantity = req.getQuantity();
        } else {
            throw new RuntimeException("Invalid movement type. Use IN, OUT, or ADJUST.");
        }

        logMovement(id, StockMovement.MovementType.valueOf(type), req.getQuantity(), "MANUAL", userId, req.getNotes());
        stockEventPublisher.publishLowStockIfCrossed(product, oldQuantity, newQuantity);   // -> Kafka "stock-events"
        return "Stock updated successfully";
    }

    // --- INTERNAL OPERATIONS (Called by Order Service) ---
    @Override
    @Transactional
    public String reserveStock(StockOperationRequest req) {
        Product product = productRepository.getProductById(req.getProductId());

        if (product == null) {
            throw new NotFoundException("Product not found");
        }

        String insufficient = "Insufficient stock for product: " + product.getName()
                + " (available: " + product.getQuantityAvailable() + ", requested: " + req.getQuantity() + ")";

        // IllegalArgumentException -> handled by GlobalExceptionHandler as 400 Bad Request with this message
        if (product.getQuantityAvailable() < req.getQuantity()) {
            throw new IllegalArgumentException(insufficient);
        }

        // The UPDATE only succeeds while quantity_available >= qty (atomic), so two orders at the same
        // time cannot both take the last items. 0 rows updated = someone else got there first.
        int updated = productRepository.reserveStock(req.getProductId(), req.getQuantity());
        if (updated == 0) {
            throw new IllegalArgumentException(insufficient);
        }
        logMovement(req.getProductId(), StockMovement.MovementType.RESERVE, req.getQuantity(), String.valueOf(req.getOrderId()), req.getPerformedBy(), "Order Reserved");
        // available stock went down by req.getQuantity(); tell managers when it crosses the low-stock threshold
        stockEventPublisher.publishLowStockIfCrossed(product, product.getQuantityAvailable(), product.getQuantityAvailable() - req.getQuantity());
        return "Stock reserved";
    }
    @Override
    @Transactional
    public String releaseStock(StockOperationRequest req) {
        productRepository.releaseStock(req.getProductId(), req.getQuantity());
        logMovement(req.getProductId(), StockMovement.MovementType.RELEASE, req.getQuantity(), String.valueOf(req.getOrderId()), req.getPerformedBy(), "Order Cancelled/Released");
        return "Stock released";
    }
    @Override
    @Transactional
    public String confirmStock(StockOperationRequest req) {
        productRepository.confirmReservedStock(req.getProductId(), req.getQuantity());
        logMovement(req.getProductId(), StockMovement.MovementType.CONFIRM, req.getQuantity(), String.valueOf(req.getOrderId()), req.getPerformedBy(), "Order Confirmed & Shipped");
        return "Stock confirmed";
    }

    // --- BATCH VERSIONS (used by order-service: one call per order, one transaction) ---
    @Override
    @Transactional
    public String reserveBatch(StockBatchRequest req, Long performedBy) {
        for (StockBatchRequest.Item item : req.getItems()) {
            reserveStock(new StockOperationRequest(req.getOrderId(), item.getProductId(), item.getQuantity(), performedBy));
        }
        return "Stock reserved";
    }

    @Override
    @Transactional
    public String releaseBatch(StockBatchRequest req, Long performedBy) {
        for (StockBatchRequest.Item item : req.getItems()) {
            releaseStock(new StockOperationRequest(req.getOrderId(), item.getProductId(), item.getQuantity(), performedBy));
        }
        return "Stock released";
    }

    @Override
    @Transactional
    public String confirmBatch(StockBatchRequest req, Long performedBy) {
        for (StockBatchRequest.Item item : req.getItems()) {
            confirmStock(new StockOperationRequest(req.getOrderId(), item.getProductId(), item.getQuantity(), performedBy));
        }
        return "Stock confirmed";
    }

    // --- AUDIT TRAIL ---
    @Override
    public List<StockMovement> getMovements(Long productId) {
        return movementRepository.findByProductIdOrderByCreatedAtDesc(productId);
    }

    private void logMovement(Long productId, StockMovement.MovementType type, Integer qty, String ref, Long performedBy, String notes) {
        StockMovement movement = new StockMovement();
        movement.setProductId(productId);
        movement.setMovementType(type);
        movement.setQuantity(qty);
        movement.setReferenceId(ref);
        movement.setPerformedBy(performedBy);
        movement.setNotes(notes);
        movementRepository.save(movement);
    }
}