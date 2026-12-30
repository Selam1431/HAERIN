package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = "spring.datasource.url="
        + "jdbc:h2:mem:product_references;MODE=MySQL")
class ProductReferenceRepositoryTest
{
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private OrderLineItemRepository orderLineItemRepository;
    @Autowired
    private ShoppingCartRepository shoppingCartRepository;
    @Autowired
    private ProductPackageRepository productPackageRepository;
    @Autowired
    private MediaAssetRepository mediaAssetRepository;

    @Test
    void existsByProductId_shouldFindOnlyTheReferencedProduct()
    {
        jdbcTemplate.update("""
                INSERT INTO order_line_items
                (order_id, product_id, sales_price, quantity, discount)
                VALUES (1, 11, 1, 1, 0)""");
        jdbcTemplate.update("""
                INSERT INTO shopping_cart (user_id, product_id, quantity)
                VALUES (1, 12, 1)""");
        jdbcTemplate.update("""
                INSERT INTO product_packages
                (product_id, ingredient_id, package_quantity)
                VALUES (13, 1, 1)""");
        jdbcTemplate.update("""
                INSERT INTO media_assets
                (product_id, kind, role, status, url, alt_text, sort_order)
                VALUES (14, 'IMAGE', 'HERO', 'PLANNED', '/x', 'x', 1)""");

        assertTrue(orderLineItemRepository.existsByProductId(11));
        assertFalse(orderLineItemRepository.existsByProductId(12));
        assertTrue(shoppingCartRepository.existsByProductId(12));
        assertFalse(shoppingCartRepository.existsByProductId(13));
        assertTrue(productPackageRepository.existsByProductId(13));
        assertFalse(productPackageRepository.existsByProductId(14));
        assertTrue(mediaAssetRepository.existsByProductId(14));
        assertFalse(mediaAssetRepository.existsByProductId(11));
    }
}
