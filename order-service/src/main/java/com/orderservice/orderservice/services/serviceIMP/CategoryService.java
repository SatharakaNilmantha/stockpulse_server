package com.orderservice.orderservice.services.serviceIMP;

import com.orderservice.orderservice.dto.CategoryDto;
import com.orderservice.orderservice.entity.Category;
import com.orderservice.orderservice.exception.DuplicateException;
import com.orderservice.orderservice.exception.NotFoundException;
import com.orderservice.orderservice.repository.CategoryRepository;
import com.orderservice.orderservice.services.CategoryServices;
import org.modelmapper.ModelMapper;
import org.modelmapper.TypeToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryService implements CategoryServices {

    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private  ModelMapper modelMapper;

    public String createCategory(CategoryDto categoryDto) {
        try {

            if (categoryRepository.existsByName(categoryDto.getName())) {
                throw new DuplicateException("Category with name '" + categoryDto.getName() + "' already exists.");
            }
            Category category = modelMapper.map(categoryDto, Category.class);
            category.setIsActive(true);
            modelMapper.map(categoryRepository.save(category), CategoryDto.class);
            return "Category created successfully";

        }catch (Exception e){
            return "An error occurred while creating the category: " + e.getMessage();
        }
    }

    public List<CategoryDto> getAllCategories() {
        List<Category> categories = categoryRepository.findAll();
        return modelMapper.map(categories, new TypeToken<List<CategoryDto>>() {}.getType());
    }



    public CategoryDto getCategoryById(Long id) {

        try {
            Category category = categoryRepository.getCategoryById(id);
            if (category == null) {
                throw new NotFoundException("Category not found");
            }
            return modelMapper.map(category, CategoryDto.class);
        }catch (Exception e){
            throw  new NotFoundException("Category with ID " + id + " not found or couldn't be getten.");
        }
    }

    public String updateCategory(Long id, CategoryDto categoryDto) {
        try {

            Category category = categoryRepository.getCategoryById(id);
            if (category == null) {
                throw new NotFoundException("Category not found");
            }
            if (categoryRepository.existsByName(categoryDto.getName())) {
                throw new DuplicateException("Category with name '" + categoryDto.getName() + "' already exists.");
            }
            category.setName(categoryDto.getName());
            category.setDescription(categoryDto.getDescription());
            category.setIsActive(categoryDto.getIsActive());

            modelMapper.map(categoryRepository.save(category), CategoryDto.class);

            return "Category updated successfully";

        } catch (Exception e) {
            return "An error occurred while updating the category: " + e.getMessage();
        }
    }

    public String deleteCategory(Long id) {
        try {
            Category category = categoryRepository.getCategoryById(id);
            if (category == null) {
                throw new NotFoundException("Category not found");
            }
            categoryRepository.delete(category);
            return "Category deleted successfully";
        } catch (Exception e) {
            return "An error occurred while deleting the category: " + e.getMessage();
        }
    }
}