package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.models.Product;
import org.yearup.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.List;
import org.yearup.repository.CategoryRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.yearup.exception.ProductDeletionConflictException;
import org.yearup.repository.MediaAssetRepository;
import org.yearup.repository.OrderLineItemRepository;
import org.yearup.repository.ProductPackageRepository;
import org.yearup.repository.ShoppingCartRepository;
import java.util.ArrayList;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
@Service
public class ProductService
{
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OrderLineItemRepository orderLineItemRepository;
    private final ShoppingCartRepository shoppingCartRepository;
    private final ProductPackageRepository productPackageRepository;
    private final MediaAssetRepository mediaAssetRepository;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          OrderLineItemRepository orderLineItemRepository,
                          ShoppingCartRepository shoppingCartRepository,
                          ProductPackageRepository productPackageRepository,
                          MediaAssetRepository mediaAssetRepository)
    {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.orderLineItemRepository = orderLineItemRepository;
        this.shoppingCartRepository = shoppingCartRepository;
        this.productPackageRepository = productPackageRepository;
        this.mediaAssetRepository = mediaAssetRepository;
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

    // Deletes a product only if nothing refers to it.
    @Transactional
    public void delete(int productId)
    {
        try
        {
            // While this lock is held, no other transaction can add a
            // reference, so the checks below stay true until the commit.
            if (productRepository
                    .findAllByIdsForUpdate(List.of(productId)).isEmpty())
            {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found"
                );
            }

            List<String> uses = findUses(productId);

            if (!uses.isEmpty())
            {
                throw new ProductDeletionConflictException(
                        "Product cannot be deleted because it is used by: "
                                + String.join(", ", uses));
            }

            productRepository.deleteById(productId);
            // Run the SQL now, so that database errors are caught here.
            productRepository.flush();
        }
        catch (DataIntegrityViolationException e)
        {
            throw new ProductDeletionConflictException(
                    "Product cannot be deleted because it is still in use", e);
        }
        catch (PessimisticLockingFailureException e)
        {
            throw new ProductDeletionConflictException(
                    "Product is being changed by another request. "
                            + "Please try again", e);
        }
    }

    // product_packages must be checked here: its foreign key cascades, so
    // MySQL would delete the recipe link instead of rejecting the request.
    private List<String> findUses(int productId)
    {
        List<String> uses = new ArrayList<>();

        if (orderLineItemRepository.existsByProductId(productId))
        {
            uses.add("orders");
        }

        if (shoppingCartRepository.existsByProductId(productId))
        {
            uses.add("shopping carts");
        }

        if (productPackageRepository.existsByProductId(productId))
        {
            uses.add("recipe ingredients");
        }

        if (mediaAssetRepository.existsByProductId(productId))
        {
            uses.add("media");
        }

        return uses;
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
