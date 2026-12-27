
package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Category;
import org.yearup.repository.CategoryRepository;
import org.yearup.repository.ProductRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest
{
    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private CategoryService categoryService;

    private Category category;

    @BeforeEach
    void setUp()
    {
        category = new Category();
        category.setCategoryId(1);
        category.setName("Fresh Market");
        category.setDescription("Fresh ingredients");
    }

    // Test 1: Retrieve all categories
    @Test
    void getAllCategories_shouldReturnAllCategories()
    {
        // Arrange
        when(categoryRepository.findAll())
                .thenReturn(List.of(category));

        // Act
        List<Category> actual = categoryService.getAllCategories();

        // Assert
        assertEquals(1, actual.size());
        assertEquals("Fresh Market", actual.getFirst().getName());

        verify(categoryRepository).findAll();
    }

    // Test 2: Retrieve an existing category
    @Test
    void getById_shouldReturnCorrectCategory()
    {
        // Arrange
        when(categoryRepository.findById(1))
                .thenReturn(Optional.of(category));

        // Act
        Category actual = categoryService.getById(1);

        // Assert
        assertEquals(1, actual.getCategoryId());
        assertEquals("Fresh Market", actual.getName());

        verify(categoryRepository).findById(1);
    }

    // Test 3: Retrieve a nonexistent category
    @Test
    void getById_shouldThrow404_whenNotFound()
    {
        // Arrange
        when(categoryRepository.findById(9999))
                .thenReturn(Optional.empty());

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> categoryService.getById(9999));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }

    // Test 4: Create a new category
    @Test
    void create_shouldSaveCategory()
    {
        // Arrange
        Category input = new Category();
        input.setName("Organic Foods");
        input.setDescription("Organic ingredients");

        when(categoryRepository.save(input))
                .thenReturn(category);

        // Act
        Category actual = categoryService.create(input);

        // Assert
        assertSame(category, actual);
        verify(categoryRepository).save(input);
    }

    // Test 5: Prevent client from assigning an ID
    @Test
    void create_shouldResetProvidedId()
    {
        // Arrange
        category.setCategoryId(999);

        when(categoryRepository.save(category))
                .thenAnswer(invocation -> {
                    Category input = invocation.getArgument(0);
                    assertEquals(0, input.getCategoryId());
                    return input;
                });

        // Act
        categoryService.create(category);

        // Assert
        assertEquals(0, category.getCategoryId());
        verify(categoryRepository).save(category);
    }

    // Test 6: Remove unnecessary spaces
    @Test
    void create_shouldTrimCategoryName()
    {
        // Arrange
        category.setName("   Fresh Market   ");

        when(categoryRepository.save(category))
                .thenReturn(category);

        // Act
        Category actual = categoryService.create(category);

        // Assert
        assertEquals("Fresh Market", actual.getName());
        verify(categoryRepository).save(category);
    }

    // Test 7: Update an existing category
    @Test
    void update_shouldUpdateExistingCategory()
    {
        // Arrange
        Category updated = new Category();
        updated.setName("  World Pantry  ");
        updated.setDescription("International ingredients");

        when(categoryRepository.findById(1))
                .thenReturn(Optional.of(category));

        when(categoryRepository.save(category))
                .thenReturn(category);

        // Act
        Category actual = categoryService.update(1, updated);

        // Assert
        assertEquals(1, actual.getCategoryId());
        assertEquals("World Pantry", actual.getName());
        assertEquals("International ingredients",
                actual.getDescription());

        verify(categoryRepository).save(category);
    }

    // Test 8: Update a nonexistent category
    @Test
    void update_shouldThrow404_whenNotFound()
    {
        // Arrange
        when(categoryRepository.findById(9999))
                .thenReturn(Optional.empty());

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> categoryService.update(9999, category));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(categoryRepository, never()).save(any());
    }

    // Test 9: Delete an empty category
    @Test
    void delete_shouldRemoveEmptyCategory()
    {
        // Arrange
        when(categoryRepository.findById(1))
                .thenReturn(Optional.of(category));

        when(productRepository.existsByCategoryId(1))
                .thenReturn(false);

        // Act
        categoryService.delete(1);

        // Assert
        verify(productRepository).existsByCategoryId(1);
        verify(categoryRepository).delete(category);
    }

    // Test 10: Delete a nonexistent category
    @Test
    void delete_shouldThrow404_whenNotFound()
    {
        // Arrange
        when(categoryRepository.findById(9999))
                .thenReturn(Optional.empty());

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> categoryService.delete(9999));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(categoryRepository, never()).delete(any());
        verifyNoInteractions(productRepository);
    }

    // Test 11: Prevent deletion when products exist
    @Test
    void delete_shouldThrow409_whenProductsExist()
    {
        // Arrange
        when(categoryRepository.findById(1))
                .thenReturn(Optional.of(category));

        when(productRepository.existsByCategoryId(1))
                .thenReturn(true);

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> categoryService.delete(1));

        // Assert
        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(categoryRepository, never()).delete(any());
    }

    // Test 12: Handle database constraint violations
    @Test
    void delete_shouldThrow409_whenDatabaseConstraintFails()
    {
        // Arrange
        when(categoryRepository.findById(1))
                .thenReturn(Optional.of(category));

        when(productRepository.existsByCategoryId(1))
                .thenReturn(false);

        doThrow(new DataIntegrityViolationException(
                "Foreign key constraint violation"))
                .when(categoryRepository).delete(category);

        // Act
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> categoryService.delete(1));

        // Assert
        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(categoryRepository).delete(category);
    }
}
