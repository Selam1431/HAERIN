package org.yearup.service;

import org.yearup.repository.projection.ProductOffer;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One product, and how many packages of it to buy for an ingredient.
 *
 * @param offer     the product and its package size
 * @param packages  the number of packages
 * @param lineTotal the price of all these packages
 */
record PackagePurchase(ProductOffer offer, int packages, BigDecimal lineTotal)
{
    /**
     * Chooses the product with the lowest total price, not the lowest price per
     * package. The lowest product ID breaks ties, so the answer is always the same.
     *
     * @param offers           the products that contain the ingredient
     * @param cartQuantities   product ID to packages already in the cart; these
     *                         reduce the stock that is left
     * @param scale            the recipe's servings
     * @param requiredQuantity the amount for the recipe's original servings
     * @param available        the amount the customer already has
     * @return the purchase; empty if no single product has enough stock
     */
    static Optional<PackagePurchase> cheapest(
            Collection<ProductOffer> offers,
            Map<Integer, Integer> cartQuantities,
            RecipeScale scale,
            BigDecimal requiredQuantity,
            BigDecimal available)
    {
        return offers.stream()
                .map(offer -> forOffer(
                        offer,
                        cartQuantities.getOrDefault(offer.productId(), 0),
                        scale.packagesNeeded(requiredQuantity, available,
                                offer.packageQuantity())
                ))
                .filter(Objects::nonNull)
                .min(Comparator.comparing(PackagePurchase::lineTotal)
                        .thenComparing(purchase ->
                                purchase.offer().productId()));
    }

    // Null when the stock left after the cart's own packages is too low
    private static PackagePurchase forOffer(
            ProductOffer offer, int inCart, BigDecimal packages)
    {
        // Compared as BigDecimal, so a huge quantity cannot overflow an int.
        // Passing this check proves that it fits into one.
        if (packages.compareTo(
                BigDecimal.valueOf((long) offer.stock() - inCart)) > 0)
        {
            return null;
        }

        return new PackagePurchase(offer, packages.intValueExact(),
                offer.price().multiply(packages));
    }
}
