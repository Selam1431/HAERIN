package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.models.Product;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.springframework.test.annotation.DirtiesContext;

@DataJpaTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@Sql(scripts = "classpath:test-insert-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class ProductRepositoryTest
{
    @Autowired
    private ProductRepository productRepository;

    @Test
    public void getById_shouldReturn_theCorrectProduct()
    {
        // arrange
        int productId = 1;

        // act
        Product actual = productRepository.findById(productId).orElse(null);

        // assert
        assertNotNull(actual, "Because product 1 should exist in the test database.");
        assertEquals(new BigDecimal("499.99"), actual.getPrice(), "Because I tried to get product 1 from the database.");
    }
    @Test
    void existsByCategoryId_shouldReturnTrue_whenProductsExist()
    {
        // Arrange
        int categoryId = 1;

        // Act
        boolean actual = productRepository.existsByCategoryId(categoryId);

        // Assert
        assertTrue(actual);
    }

    @Test
    void existsByCategoryId_shouldReturnFalse_whenNoProductsExist()
    {
        // Arrange
        int categoryId = 9999;

        // Act
        boolean actual = productRepository.existsByCategoryId(categoryId);

        // Assert
        assertFalse(actual);
    }
}
