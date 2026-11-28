package com.inventoryservice.inventoryservice.services;

import com.inventoryservice.inventoryservice.dto.CategoryDto;

import java.util.List;

public interface CategoryServices {
    public String createCategory(CategoryDto categoryDto);

    public List<CategoryDto> getAllCategories();

    public CategoryDto getCategoryById(Long id);
    public String updateCategory(Long id, CategoryDto categoryDto);

    public String deleteCategory(Long id);

}
