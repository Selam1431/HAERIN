
package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.models.Category;


import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Sql(scripts = "classpath:test-insert-data.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class CategoryRepositoryTest
{
    @Autowired
    private CategoryRepository categoryRepository;

    // Test 1: Retrieve all categories
    @Test
    void findAll_shouldReturnAllCategories()
    {
        // Arrange
        int expected = 3;

        // Act
        List<Category> actual = categoryRepository.findAll();

        // Assert
        assertEquals(expected, actual.size());
    }

    // Test 2: Retrieve an existing category
    @Test
    void findById_shouldReturnCorrectCategory()
    {
        // Arrange
        Category expected = categoryRepository.findAll()
                .stream()
                .filter(c -> "Electronics".equals(c.getName()))
                .findFirst()
                .orElseThrow();

        // Act
        Category actual = categoryRepository
                .findById(expected.getCategoryId())
                .orElse(null);

        // Assert
        assertNotNull(actual);
        assertEquals("Electronics", actual.getName());
    }

    // Test 3: Retrieve a nonexistent category
    @Test
    void findById_shouldReturnEmpty_whenNotFound()
    {
        // Arrange
        int categoryId = 9999;

        // Act
        Optional<Category> actual =
                categoryRepository.findById(categoryId);

        // Assert
        assertTrue(actual.isEmpty());
    }

    // Test 4: Create a new category
    @Test
    void save_shouldCreateCategory()
    {
        // Arrange
        Category category = new Category();
        category.setName("Organic Foods");
        category.setDescription("Fresh organic ingredients");

        // Act
        Category saved = categoryRepository.saveAndFlush(category);

        // Assert
        assertTrue(saved.getCategoryId() > 0);
        assertEquals("Organic Foods", saved.getName());
        assertEquals("Fresh organic ingredients",
                saved.getDescription());
        assertEquals(4, categoryRepository.count());
    }

    // Test 5: Update an existing category
    @Test
    void save_shouldUpdateCategory()
    {
        // Arrange
        Category existing = categoryRepository.findAll().getFirst();
        int categoryId = existing.getCategoryId();

        existing.setName("Updated Category");
        existing.setDescription("Updated description");

        // Act
        categoryRepository.saveAndFlush(existing);

        Category actual = categoryRepository.findById(categoryId)
                .orElseThrow();

        // Assert
        assertEquals("Updated Category", actual.getName());
        assertEquals("Updated description", actual.getDescription());
        assertEquals(3, categoryRepository.count());
    }

    // Test 6: Delete an empty category
    @Test
    void delete_shouldRemoveCategory()
    {
        // Arrange
        Category category = new Category();
        category.setName("Temporary Category");
        category.setDescription("Created for deletion testing");

        Category saved = categoryRepository.saveAndFlush(category);
        int categoryId = saved.getCategoryId();

        // Act
        categoryRepository.deleteById(categoryId);
        categoryRepository.flush();

        // Assert
        assertFalse(categoryRepository.existsById(categoryId));
        assertEquals(3, categoryRepository.count());
    }
}
