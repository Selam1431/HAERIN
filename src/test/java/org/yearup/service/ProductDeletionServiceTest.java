package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.exception.ProductDeletionConflictException;
import org.yearup.models.Product;
import org.yearup.repository.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductDeletionServiceTest
{
    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private OrderLineItemRepository orderLineItemRepository;
    @Mock
    private ShoppingCartRepository shoppingCartRepository;
    @Mock
    private ProductPackageRepository productPackageRepository;
    @Mock
    private MediaAssetRepository mediaAssetRepository;

    @InjectMocks
    private ProductService productService;

    private void productExists()
    {
        when(productRepository.findAllByIdsForUpdate(List.of(1)))
                .thenReturn(List.of(new Product()));
    }

    private String conflictMessage()
    {
        return assertThrows(ProductDeletionConflictException.class,
                () -> productService.delete(1)).getMessage();
    }

    @Test
    void delete_shouldLockTheProductBeforeCheckingAndDeleting()
    {
        productExists();

        productService.delete(1);

        var order = inOrder(productRepository, orderLineItemRepository);
        order.verify(productRepository).findAllByIdsForUpdate(List.of(1));
        order.verify(orderLineItemRepository).existsByProductId(1);
        order.verify(productRepository).deleteById(1);
        order.verify(productRepository).flush();
    }

    @Test
    void delete_shouldNameEveryUseAndDeleteNothing()
    {
        productExists();
        when(shoppingCartRepository.existsByProductId(1)).thenReturn(true);
        when(mediaAssetRepository.existsByProductId(1)).thenReturn(true);

        assertEquals("Product cannot be deleted because it is used by: "
                + "shopping carts, media", conflictMessage());
        verify(productRepository, never()).deleteById(anyInt());
    }

    @Test
    void delete_shouldReturn404_whenAnotherRequestDeletedTheProduct()
    {
        when(productRepository.findAllByIdsForUpdate(List.of(1)))
                .thenReturn(List.of());

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                ResponseStatusException.class,
                () -> productService.delete(1)).getStatusCode());
    }

    @Test
    void delete_shouldHideDatabaseDetails_whenAConstraintFails()
    {
        productExists();
        doThrow(new DataIntegrityViolationException("fk_secret SQL"))
                .when(productRepository).flush();

        assertEquals("Product cannot be deleted because it is still in use",
                conflictMessage());
    }

    @Test
    void delete_shouldReportAConflict_whenTheLockCannotBeTaken()
    {
        when(productRepository.findAllByIdsForUpdate(List.of(1)))
                .thenThrow(new CannotAcquireLockException("deadlock SQL"));

        assertEquals("Product is being changed by another request. "
                + "Please try again", conflictMessage());
    }
}
