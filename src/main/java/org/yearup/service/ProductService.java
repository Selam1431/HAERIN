package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.models.Product;
import org.yearup.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.List;
import org.yearup.repository.CategoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
@Service
public class ProductService
{
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository)
    {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    public List<Product> search(Integer categoryId, BigDecimal minPrice, BigDecimal maxPrice, String subCategory)
    {
        List<Product> products = categoryId != null
                ? productRepository.findByCategoryId(categoryId)
                : productRepository.findAll();

        return products.stream()
                       .filter(p -> minPrice == null || p.getPrice().compareTo(minPrice) >= 0)
                       .filter(p -> maxPrice == null || p.getPrice().compareTo(maxPrice) <= 0)
                       .filter(p -> subCategory == null || subCategory.equalsIgnoreCase(p.getSubCategory()))
                       .toList();
    }

    public List<Product> listByCategoryId(int categoryId)
    {
        return productRepository.findByCategoryId(categoryId);
    }

    public Product getById(int productId)
    {
        return productRepository.findById(productId).orElse(null);
    }

    public Product create(Product product)
    {
        validateCategory(product.getCategoryId());
        product.setProductId(0);
        return productRepository.save(product);
    }
    @Transactional
    public Product update(int productId, Product product)
    {
        Product existing = productRepository
                .findAllByIdsForUpdate(List.of(productId))
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found"
                ));
        validateCategory(product.getCategoryId());
        existing.setName(product.getName());
        existing.setPrice(product.getPrice());
        existing.setCategoryId(product.getCategoryId());
        existing.setDescription(product.getDescription());
        existing.setSubCategory(product.getSubCategory());
        existing.setStock(product.getStock());
        existing.setFeatured(product.isFeatured());
        existing.setImageUrl(product.getImageUrl());
        return existing;
    }

    public void delete(int productId)
    {
        productRepository.deleteById(productId);
    }

    private void validateCategory(int categoryId)
    {
        if (!categoryRepository.existsById(categoryId))
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Category does not exist"
            );
        }
    }
    public List<Product> getByIds(List<Integer> productIds)
    {
        return productRepository.findAllById(productIds);
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Product> getByIdsForUpdate(List<Integer> productIds)
    {
        if (productIds.isEmpty())
        {
            return List.of();
        }

        return productRepository.findAllByIdsForUpdate(productIds);
    }

}
