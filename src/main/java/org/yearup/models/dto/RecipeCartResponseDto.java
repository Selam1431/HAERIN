package org.yearup.models.dto;

import org.yearup.models.ShoppingCart;

import java.math.BigDecimal;
import java.util.List;

// addedSubtotal covers this operation only. cart holds the complete cart.
public record RecipeCartResponseDto(
        int recipeId,
        String recipeName,
        int originalServings,
        int requestedServings,
        List<AddedItem> addedItems,
        BigDecimal addedSubtotal,
        List<SkippedIngredient> excluded,
        List<SkippedIngredient> optionalNotIncluded,
        List<SkippedIngredient> unconfirmedStaples,
        List<SkippedIngredient> unavailable,
        ShoppingCart cart
)
{
    public RecipeCartResponseDto
    {
        addedItems = List.copyOf(addedItems);
        excluded = List.copyOf(excluded);
        optionalNotIncluded = List.copyOf(optionalNotIncluded);
        unconfirmedStaples = List.copyOf(unconfirmedStaples);
        unavailable = List.copyOf(unavailable);
    }

    // requiredQuantity is what the recipe needs. packageQuantity is what one
    // grocery package holds. Both are in unit.
    public record AddedItem(
            int ingredientId,
            String ingredientName,
            BigDecimal requiredQuantity,
            String unit,
            int productId,
            String productName,
            BigDecimal packageQuantity,
            int packagesAdded,
            BigDecimal unitPrice,
            BigDecimal lineTotal
    )
    {
    }

    public record SkippedIngredient(
            int ingredientId,
            String name,
            BigDecimal requiredQuantity,
            String unit
    )
    {
    }
}
