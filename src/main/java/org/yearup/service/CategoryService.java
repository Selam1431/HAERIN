package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.models.Category;
import org.yearup.repository.CategoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

@Service
public class CategoryService
{
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository)

    {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    public List<Category> getAllCategories()
    {
        // get all categories
        return categoryRepository.findAll();
    }

    public Category getById(int categoryId)
    {
        // get category by id
        return categoryRepository.findById(categoryId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
    }

    public Category create(Category category)
    {
        // create a new category
        category.setCategoryId(0);
        category.setName(category.getName().trim());
        return categoryRepository.save(category);

    }

    public Category update(int categoryId, Category category)
    {
        // update category and return the updated category
        Category existing = getById(categoryId);
        existing.setName(category.getName().trim());
        existing.setDescription(category.getDescription());
        return categoryRepository.save(existing);

    }

    public void delete(int categoryId)
    {
        // delete category
        Category existing = getById(categoryId);

        if (productRepository.existsByCategoryId(categoryId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "cannot delete a category that contains products"
            );
        }
        try {
            categoryRepository.delete(existing);
        }
        catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Category is referenced by other records", e
            );
        }

    }
}
