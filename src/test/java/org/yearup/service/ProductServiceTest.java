package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.yearup.models.Product;
import org.yearup.repository.ProductRepository;
import org.yearup.repository.CategoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest
{
    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private ProductService productService;

    private Product bananas;
    private Product ginger;
    private Product rice;

    @BeforeEach
    void setUp()
    {
        bananas = new Product();
        bananas.setProductId(1);
        bananas.setName("Organic Bananas");
        bananas.setPrice(new BigDecimal("3.99"));
        bananas.setCategoryId(1);
        bananas.setSubCategory("Fruit");
        bananas.setFeatured(true);

        ginger = new Product();
        ginger.setProductId(2);
        ginger.setName("Fresh Ginger");
        ginger.setPrice(new BigDecimal("1.99"));
        ginger.setCategoryId(1);
        ginger.setSubCategory("Aromatics");
        ginger.setFeatured(false);

        rice = new Product();
        rice.setProductId(3);
        rice.setName("Jasmine Rice");
        rice.setPrice(new BigDecimal("6.99"));
        rice.setCategoryId(3);
        rice.setSubCategory("Grains");
        rice.setFeatured(true);
    }

    // ==========================================
    // PRODUCT SEARCH TESTS
    // ==========================================

    // Test 1: Featured and non-featured products
    @Test
    void search_shouldReturnFeaturedAndNonFeaturedProducts()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result =
                productService.search(null, null, null, null);

        assertEquals(3, result.size());
        assertTrue(result.contains(ginger));

        verify(productRepository).findAll();
    }

    // Test 2: Category filtering
    @Test
    void search_shouldFilterByCategory()
    {
        when(productRepository.findByCategoryId(1))
                .thenReturn(List.of(bananas, ginger));

        List<Product> result =
                productService.search(1, null, null, null);

        assertEquals(2, result.size());
        assertTrue(result.contains(ginger));
        assertFalse(result.contains(rice));

        verify(productRepository).findByCategoryId(1);
        verify(productRepository, never()).findAll();
    }

    // Test 3: Minimum price filtering
    @Test
    void search_shouldFilterByMinimumPrice()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null,
                new BigDecimal("3.99"),
                null,
                null
        );

        assertEquals(List.of(bananas, rice), result);
    }

    // Test 4: Maximum price filtering
    @Test
    void search_shouldFilterByMaximumPrice()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null,
                null,
                new BigDecimal("3.99"),
                null
        );

        assertEquals(List.of(bananas, ginger), result);
    }

    // Test 5: Price range filtering
    @Test
    void search_shouldFilterByPriceRange()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null,
                new BigDecimal("2.00"),
                new BigDecimal("5.00"),
                null
        );

        assertEquals(List.of(bananas), result);
    }

    // Test 6: Subcategory filtering
    @Test
    void search_shouldFilterBySubCategory()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null, null, null, "Aromatics"
        );

        assertEquals(List.of(ginger), result);
    }

    // Test 7: Case-insensitive subcategory filtering
    @Test
    void search_shouldIgnoreSubCategoryCase()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null, null, null, "aromatics"
        );

        assertEquals(List.of(ginger), result);
    }

    // Test 8: Combined search filters
    @Test
    void search_shouldApplyCombinedFilters()
    {
        when(productRepository.findByCategoryId(1))
                .thenReturn(List.of(bananas, ginger));

        List<Product> result = productService.search(
                1,
                new BigDecimal("1.00"),
                new BigDecimal("3.00"),
                "Aromatics"
        );

        assertEquals(List.of(ginger), result);
    }

    // Test 9: No matching products
    @Test
    void search_shouldReturnEmptyList_whenNoProductsMatch()
    {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null,
                new BigDecimal("100.00"),
                null,
                null
        );

        assertTrue(result.isEmpty());
    }

    // Test 10: Nonexistent category
    @Test
    void search_shouldReturnEmptyList_whenCategoryDoesNotExist()
    {
        when(productRepository.findByCategoryId(999))
                .thenReturn(List.of());

        List<Product> result =
                productService.search(999, null, null, null);

        assertTrue(result.isEmpty());
    }

    // ==========================================
    // PRODUCT CREATION TESTS
    // ==========================================

    // Test 11: Create product with valid category
    @Test
    void create_shouldSaveProductWithValidCategory()
    {
        when(categoryRepository.existsById(1))
                .thenReturn(true);

        when(productRepository.save(bananas))
                .thenReturn(bananas);

        Product result = productService.create(bananas);

        assertEquals(0, result.getProductId());
        assertEquals("Organic Bananas", result.getName());

        verify(categoryRepository).existsById(1);
        verify(productRepository).save(bananas);
    }

    // Test 12: Reject nonexistent category
    @Test
    void create_shouldRejectNonexistentCategory()
    {
        bananas.setCategoryId(9999);

        when(categoryRepository.existsById(9999))
                .thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> productService.create(bananas)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verify(productRepository, never())
                .save(any(Product.class));
    }

    // ==========================================
    // PRODUCT UPDATE AND INVENTORY LOCKING TESTS
    // ==========================================

    // Test 13: Update stock using the locking query
    @Test
    void update_shouldUpdateStock()
    {
        bananas.setStock(100);

        Product updatedProduct = new Product();
        updatedProduct.setName("Organic Bananas");
        updatedProduct.setPrice(new BigDecimal("3.99"));
        updatedProduct.setCategoryId(1);
        updatedProduct.setStock(150);

        when(productRepository.findAllByIdsForUpdate(List.of(1)))
                .thenReturn(List.of(bananas));

        when(categoryRepository.existsById(1))
                .thenReturn(true);

        Product result = productService.update(1, updatedProduct);

        assertEquals(150, result.getStock());
        assertEquals(1, result.getProductId());
        assertSame(bananas, result);

        verify(productRepository)
                .findAllByIdsForUpdate(List.of(1));

        verify(productRepository, never())
                .save(any(Product.class));
    }

    // Test 14: Missing product returns 404
    @Test
    void update_shouldReturn404_whenProductDoesNotExist()
    {
        when(productRepository.findAllByIdsForUpdate(List.of(999)))
                .thenReturn(List.of());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> productService.update(999, bananas)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode()
        );

        verifyNoInteractions(categoryRepository);

        verify(productRepository, never())
                .save(any(Product.class));
    }

    // Test 15: Invalid category must not modify the product
    @Test
    void update_shouldRejectInvalidCategoryWithoutChangingProduct()
    {
        bananas.setStock(100);

        Product updatedProduct = new Product();
        updatedProduct.setCategoryId(9999);
        updatedProduct.setStock(150);

        when(productRepository.findAllByIdsForUpdate(List.of(1)))
                .thenReturn(List.of(bananas));

        when(categoryRepository.existsById(9999))
                .thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> productService.update(1, updatedProduct)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(100, bananas.getStock());
        assertEquals(1, bananas.getCategoryId());
        assertEquals("Organic Bananas", bananas.getName());

        verify(productRepository, never())
                .save(any(Product.class));
    }

    // Test 16: Lock product before validating the category
    @Test
    void update_shouldLockProductBeforeValidatingCategory()
    {
        Product updatedProduct = new Product();
        updatedProduct.setName("Organic Bananas");
        updatedProduct.setPrice(new BigDecimal("3.99"));
        updatedProduct.setCategoryId(1);
        updatedProduct.setStock(150);

        when(productRepository.findAllByIdsForUpdate(List.of(1)))
                .thenReturn(List.of(bananas));

        when(categoryRepository.existsById(1))
                .thenReturn(true);

        productService.update(1, updatedProduct);

        InOrder order = inOrder(
                productRepository,
                categoryRepository
        );

        order.verify(productRepository)
                .findAllByIdsForUpdate(List.of(1));

        order.verify(categoryRepository)
                .existsById(1);

        assertEquals(150, bananas.getStock());

        verify(productRepository, never())
                .save(any(Product.class));
    }

    // ==========================================
    // BATCH PRODUCT LOCKING TESTS
    // ==========================================

    // Test 17: Retrieve and lock products in one repository call
    @Test
    void getByIdsForUpdate_shouldRetrieveProductsInSingleRepositoryCall()
    {
        List<Integer> productIds = List.of(1, 2, 3);

        when(productRepository.findAllByIdsForUpdate(productIds))
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result =
                productService.getByIdsForUpdate(productIds);

        assertEquals(List.of(bananas, ginger, rice), result);

        verify(productRepository, times(1))
                .findAllByIdsForUpdate(productIds);

        verifyNoMoreInteractions(productRepository);
    }

    // Test 18: Avoid unnecessary queries for empty lists
    @Test
    void getByIdsForUpdate_shouldAvoidQuery_whenIdsAreEmpty()
    {
        List<Product> result =
                productService.getByIdsForUpdate(List.of());

        assertTrue(result.isEmpty());

        verifyNoInteractions(productRepository);
    }
}