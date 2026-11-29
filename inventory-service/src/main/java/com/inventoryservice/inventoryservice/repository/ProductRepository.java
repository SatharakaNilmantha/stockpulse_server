package com.inventoryservice.inventoryservice.repository;

import com.inventoryservice.inventoryservice.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findBySku(String sku);

    @Query(value="SELECT* FROM products WHERE id=?1 " ,nativeQuery = true)
    Product getProductById(long id);

    @Query(value="SELECT* FROM products WHERE sku=?1 " ,nativeQuery = true)
    Product getProductBySku(String sku);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET quantity_available = quantity_available + ?2 WHERE id = ?1", nativeQuery = true)
    int addStock(Long id, int qty);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET quantity_available = quantity_available - ?2 WHERE id = ?1", nativeQuery = true)
    int deductStock(Long id, int qty);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET quantity_available = ?2 WHERE id = ?1", nativeQuery = true)
    int adjustStock(Long id, int newQty);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET quantity_available = quantity_available - ?2, quantity_reserved = quantity_reserved + ?2 WHERE id = ?1 AND quantity_available >= ?2", nativeQuery = true)
    int reserveStock(Long id, int qty);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET quantity_reserved = quantity_reserved - ?2, quantity_available = quantity_available + ?2 WHERE id = ?1", nativeQuery = true)
    int releaseStock(Long id, int qty);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET quantity_reserved = quantity_reserved - ?2 WHERE id = ?1", nativeQuery = true)
    int confirmReservedStock(Long id, int qty);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE products SET is_active = false WHERE id = ?1", nativeQuery = true)
    void softDeleteProduct(Long id);
}