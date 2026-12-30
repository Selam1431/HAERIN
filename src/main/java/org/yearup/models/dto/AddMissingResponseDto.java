package org.yearup.models.dto;

import org.yearup.models.PurchaseStatus;
import org.yearup.models.ShoppingCart;

import java.math.BigDecimal;
import java.util.List;

// addedItems is empty when nothing was left to add.
public record AddMissingResponseDto(
        int recipeId,
        String recipeName,
        int servings,
        List<AddedPackage> addedItems,
        BigDecimal addedSubtotal,
        List<UnavailableIngredient> unavailable,
        ShoppingCart cart
)
{
    public record AddedPackage(
            int ingredientId,
            String ingredientName,
            BigDecimal missingQuantity,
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

    // reason is NOT_SOLD or INSUFFICIENT_STOCK.
    public record UnavailableIngredient(
            int ingredientId,
            String name,
            BigDecimal missingQuantity,
            String unit,
            PurchaseStatus reason
    )
    {
    }
}
