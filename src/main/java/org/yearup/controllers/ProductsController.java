package org.yearup.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.exception.ProductDeletionConflictException;
import org.yearup.models.Product;
import org.yearup.models.dto.ApiErrorDto;
import org.yearup.service.ProductService;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;

/**
 * Product endpoints. Everyone may read products. Only administrators may add,
 * change or delete them.
 */
@RestController
@RequestMapping("products")
@CrossOrigin
public class ProductsController
{
    private final ProductService productService;

    public ProductsController(ProductService productService)
    {
        this.productService = productService;
    }

    /**
     * Searches the catalog. Without filters, every product is returned.
     *
     * @param categoryId  the {@code cat} parameter, or {@code null}
     * @param minPrice    the lowest price, inclusive, or {@code null}
     * @param maxPrice    the highest price, inclusive, or {@code null}
     * @param subCategory the subcategory, or {@code null}
     * @return the products that match every given filter
     */
    @GetMapping("")
    @PreAuthorize("permitAll()")
    public List<Product> search(@RequestParam(name="cat", required = false) Integer categoryId,
                                @RequestParam(name="minPrice", required = false) BigDecimal minPrice,
                                @RequestParam(name="maxPrice", required = false) BigDecimal maxPrice,
                                @RequestParam(name="subCategory", required = false) String subCategory)
    {
        return productService.search(categoryId, minPrice, maxPrice, subCategory);
    }

    @GetMapping("{id}")
    @PreAuthorize("permitAll()")
    public Product getById(@PathVariable int id)
    {
        Product product = productService.getById(id);

        if (product == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);

        return product;
    }

    @PostMapping()
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    public ResponseEntity<Product> addProduct(@Valid @RequestBody Product product)
    {
        Product saved = productService.create(product);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /**
     * Replaces a product. Administrators only: other users get 403, and requests
     * without a valid token get 401.
     *
     * @param id      the product to change
     * @param product all of the new values, including the stock
     * @return the updated product
     * @throws ResponseStatusException 404 if the product does not exist, or 400
     *         if the category does not exist
     */
    @PutMapping("{id}")
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    public Product updateProduct(@PathVariable int id, @Valid @RequestBody Product product)
    {
        if (productService.getById(id) == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);

        return productService.update(id, product);
    }

    /**
     * Deletes a product that nothing refers to. Administrators only.
     *
     * @param id the product to delete
     * @return 204 No Content; 409 Conflict if the product is still in use
     * @throws ResponseStatusException 404 if the product does not exist
     */
    @DeleteMapping("{id}")
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    public ResponseEntity<Void> deleteProduct(@PathVariable int id)
    {
        if (productService.getById(id) == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);

        productService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // The service writes these messages for the client, so they are safe.
    @ExceptionHandler(ProductDeletionConflictException.class)
    public ResponseEntity<ApiErrorDto> handleDeletionConflict(
            ProductDeletionConflictException exception)
    {
        HttpStatus status = HttpStatus.CONFLICT;

        return ResponseEntity.status(status).body(new ApiErrorDto(
                status.value(),
                status.getReasonPhrase(),
                exception.getMessage()
        ));
    }
}
