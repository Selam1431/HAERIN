
package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.yearup.models.Product;
import org.yearup.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private ProductService productService;

    private Product bananas;
    private Product ginger;
    private Product rice;

    @BeforeEach
    void setUp() {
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

    // Regression test: non-featured products must not disappear.
    @Test
    void search_shouldReturnFeaturedAndNonFeaturedProducts() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result =
                productService.search(null, null, null, null);

        assertEquals(3, result.size());
        assertTrue(result.contains(ginger));

        verify(productRepository).findAll();
    }

    @Test
    void search_shouldFilterByCategory() {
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

    @Test
    void search_shouldFilterByMinimumPrice() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null, new BigDecimal("3.99"), null, null);

        assertEquals(List.of(bananas, rice), result);
    }

    @Test
    void search_shouldFilterByMaximumPrice() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null, null, new BigDecimal("3.99"), null);

        assertEquals(List.of(bananas, ginger), result);
    }

    @Test
    void search_shouldFilterByPriceRange() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null,
                new BigDecimal("2.00"),
                new BigDecimal("5.00"),
                null);

        assertEquals(List.of(bananas), result);
    }

    @Test
    void search_shouldFilterBySubCategory() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result =
                productService.search(null, null, null, "Aromatics");

        assertEquals(List.of(ginger), result);
    }

    @Test
    void search_shouldIgnoreSubCategoryCase() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result =
                productService.search(null, null, null, "aromatics");

        assertEquals(List.of(ginger), result);
    }

    @Test
    void search_shouldApplyCombinedFilters() {
        when(productRepository.findByCategoryId(1))
                .thenReturn(List.of(bananas, ginger));

        List<Product> result = productService.search(
                1,
                new BigDecimal("1.00"),
                new BigDecimal("3.00"),
                "Aromatics");

        assertEquals(List.of(ginger), result);
    }

    @Test
    void search_shouldReturnEmptyList_whenNoProductsMatch() {
        when(productRepository.findAll())
                .thenReturn(List.of(bananas, ginger, rice));

        List<Product> result = productService.search(
                null, new BigDecimal("100.00"), null, null);

        assertTrue(result.isEmpty());
    }

    @Test
    void search_shouldReturnEmptyList_whenCategoryDoesNotExist() {
        when(productRepository.findByCategoryId(999))
                .thenReturn(List.of());

        List<Product> result =
                productService.search(999, null, null, null);

        assertTrue(result.isEmpty());
    }
}
