package com.inventoryservice.inventoryservice.repository;

import com.inventoryservice.inventoryservice.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findByName(String name);
    List<Category> findByIsActiveTrue();

    @Query(value="SELECT* FROM categories WHERE id=?1 " ,nativeQuery = true)
    Category getCategoryById(long id);

    boolean existsByName(String name);
}