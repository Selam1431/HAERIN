package org.yearup.service;

import org.yearup.models.CoverageStatus;
import org.yearup.models.PurchaseStatus;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One recipe ingredient compared with the cart. purchase is null unless a
 * missing amount can be bought. coverage is the covered share from 0 to 1.
 */
record EvaluatedIngredient(
        RecipeIngredientRow row,
        boolean required,
        CoverageStatus coverageStatus,
        BigDecimal cartQuantity,
        BigDecimal missingQuantity,
        BigDecimal coverage,
        PurchaseStatus purchaseStatus,
        PackagePurchase purchase,
        boolean cartExceedsStock)
{
    static EvaluatedIngredient of(
            RecipeIngredientRow row,
            List<ProductOffer> offers,
            Map<Integer, Integer> cartQuantities,
            IngredientSelection selection,
            RecipeScale scale)
    {
        int id = row.ingredientId();
        BigDecimal inCart = quantityInCart(offers, cartQuantities);
        boolean cartExceedsStock = offers.stream().anyMatch(offer ->
                cartQuantities.getOrDefault(offer.productId(), 0)
                        > offer.stock());
        boolean confirmed = selection.atHomeIds().contains(id);
        boolean chosenStaple = selection.stapleIds().contains(id);

        // A staple counts only when the customer buys it. Buying an optional
        // staple also includes it. See DATA_RULES.md.
        boolean required = chosenStaple
                || (!row.staple() || (inCart.signum() > 0 && !confirmed))
                && (!row.optional() || selection.optionalIds().contains(id));

        CoverageStatus coverageStatus;

        if (confirmed)
        {
            coverageStatus = CoverageStatus.CONFIRMED_BY_CUSTOMER;
        }
        else if (scale.isCovered(row.requiredQuantity(), inCart))
        {
            coverageStatus = CoverageStatus.IN_CART;
        }
        else if (inCart.signum() > 0)
        {
            coverageStatus = CoverageStatus.PARTIAL;
        }
        else if (row.staple() && !chosenStaple)
        {
            coverageStatus = CoverageStatus.UNCONFIRMED_STAPLE;
        }
        else
        {
            coverageStatus = CoverageStatus.MISSING;
        }

        if (isCovered(coverageStatus))
        {
            return new EvaluatedIngredient(row, required, coverageStatus,
                    inCart, BigDecimal.ZERO.setScale(2), BigDecimal.ONE,
                    PurchaseStatus.NOT_NEEDED, null, cartExceedsStock);
        }

        Optional<PackagePurchase> purchase = PackagePurchase.cheapest(
                offers, cartQuantities, scale, row.requiredQuantity(), inCart);

        PurchaseStatus purchaseStatus = offers.isEmpty()
                ? PurchaseStatus.NOT_SOLD
                : purchase.isPresent()
                        ? PurchaseStatus.AVAILABLE
                        : PurchaseStatus.INSUFFICIENT_STOCK;

        return new EvaluatedIngredient(row, required, coverageStatus, inCart,
                scale.missingQuantity(row.requiredQuantity(), inCart),
                scale.coverage(row.requiredQuantity(), inCart),
                purchaseStatus, purchase.orElse(null), cartExceedsStock);
    }

    boolean isCovered()
    {
        return isCovered(coverageStatus);
    }

    private static boolean isCovered(CoverageStatus status)
    {
        return status == CoverageStatus.IN_CART
                || status == CoverageStatus.CONFIRMED_BY_CUSTOMER;
    }

    // Adds up every product in the cart that supplies the ingredient. Each
    // product supplies exactly one ingredient, so nothing is counted twice.
    private static BigDecimal quantityInCart(
            List<ProductOffer> offers, Map<Integer, Integer> cartQuantities)
    {
        return offers.stream()
                .map(offer -> offer.packageQuantity().multiply(
                        BigDecimal.valueOf(cartQuantities.getOrDefault(
                                offer.productId(), 0))))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
