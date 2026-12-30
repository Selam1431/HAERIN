package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Recipe lines and the products that supply them
@DataJpaTest
@Sql("classpath:recipe-test-data.sql")
class RecipeIngredientRepositoryTest
{
    @Autowired
    private RecipeIngredientRepository recipeIngredientRepository;

    @Autowired
    private ProductPackageRepository productPackageRepository;

    @Test
    void findRowsByRecipeId_shouldFollowSortOrderNotInsertionOrder()
    {
        assertEquals(List.of("Ground beef", "Egg", "Gochujang", "Nori",
                        "Salt", "Sesame seed"),
                recipeIngredientRepository.findRowsByRecipeId(1).stream()
                        .map(RecipeIngredientRow::name).toList());
    }

    @Test
    void findRowsByRecipeId_shouldMapQuantitiesAndFlags()
    {
        List<RecipeIngredientRow> rows =
                recipeIngredientRepository.findRowsByRecipeId(1);

        assertEquals(new RecipeIngredientRow(2, "Ground beef",
                new BigDecimal("300.00"), "g", new BigDecimal("300.00"), "G",
                "thinly sliced", false, false), rows.get(0));
        assertTrue(rows.get(4).staple());
        assertTrue(rows.get(5).optional());
    }

    @Test
    void findOffersByIngredientIds_shouldReturnEveryProductInIdOrder()
    {
        List<ProductOffer> offers = productPackageRepository
                .findOffersByIngredientIds(List.of(2, 1, 5));

        // Nothing sold matches ingredient 5.
        assertEquals(List.of(1, 2, 3), offers.stream()
                .map(ProductOffer::productId).toList());
        assertEquals(new ProductOffer(1, 1, "Eggs 12ct",
                new BigDecimal("3.99"), 10, "eggs.jpg",
                new BigDecimal("12.00")), offers.getFirst());
    }
}
