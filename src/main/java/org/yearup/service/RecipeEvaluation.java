package org.yearup.service;

import org.yearup.models.CoverageStatus;
import org.yearup.models.PurchaseStatus;
import org.yearup.repository.projection.RecipeCandidate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;

/**
 * A recipe compared with one cart. Each recipe is evaluated on its own: the
 * same cart packages may count toward several recipes.
 */
record RecipeEvaluation(
        RecipeCandidate recipe,
        RecipeScale scale,
        IngredientSelection selection,
        List<EvaluatedIngredient> ingredients)
{
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    // Best first. The recipe ID makes the order the same every time.
    // The two shares are compared as fractions, so nothing is rounded.
    static final Comparator<RecipeEvaluation> RANKING = Comparator
            .comparing(RecipeEvaluation::missingPurchasable).reversed()
            .thenComparing((a, b) -> Integer.compare(
                    b.coveredCount() * a.requiredCount(),
                    a.coveredCount() * b.requiredCount()))
            .thenComparing((a, b) -> b.coverageSum()
                    .multiply(BigDecimal.valueOf(a.requiredCount()))
                    .compareTo(a.coverageSum()
                            .multiply(BigDecimal.valueOf(b.requiredCount()))))
            .thenComparing(evaluation ->
                    evaluation.requiredCount() - evaluation.coveredCount())
            .thenComparing(RecipeEvaluation::additionalCost)
            .thenComparing(evaluation -> evaluation.recipe().recipeId());

    List<EvaluatedIngredient> required()
    {
        return ingredients.stream()
                .filter(EvaluatedIngredient::required).toList();
    }

    int requiredCount()
    {
        return required().size();
    }

    int coveredCount()
    {
        return (int) required().stream()
                .filter(EvaluatedIngredient::isCovered).count();
    }

    // Null when the recipe has no required ingredients
    Integer matchPercent()
    {
        BigDecimal percent = percent(BigDecimal.valueOf(coveredCount()), 0);

        return percent == null ? null : percent.intValueExact();
    }

    BigDecimal quantityCoveragePercent()
    {
        return percent(coverageSum(), 1);
    }

    boolean requiredInCart()
    {
        return requiredCount() > 0 && required().stream().allMatch(item ->
                item.coverageStatus() == CoverageStatus.IN_CART);
    }

    boolean missingPurchasable()
    {
        return required().stream().allMatch(item -> item.isCovered()
                || item.purchaseStatus() == PurchaseStatus.AVAILABLE);
    }

    // Every ingredient that is not optional, including staples
    boolean confirmedAtHome()
    {
        List<EvaluatedIngredient> needed = ingredients.stream()
                .filter(item -> item.required() || !item.row().optional())
                .toList();

        return !needed.isEmpty() && needed.stream().allMatch(item ->
                item.coverageStatus() == CoverageStatus.CONFIRMED_BY_CUSTOMER);
    }

    // The packages that would complete the recipe, as far as they can be bought
    List<EvaluatedIngredient> toPurchase()
    {
        return required().stream()
                .filter(item -> item.purchase() != null).toList();
    }

    List<EvaluatedIngredient> notPurchasable()
    {
        return required().stream()
                .filter(item -> !item.isCovered() && item.purchase() == null)
                .toList();
    }

    BigDecimal additionalCost()
    {
        return toPurchase().stream()
                .map(item -> item.purchase().lineTotal())
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    /**
     * Identifies exactly what would be bought: the products, packages and
     * prices, and what cannot be bought. A total alone would miss a change
     * that happens to cost the same. It is only compared with a value that
     * the server has just calculated again, so it does not need to be secret.
     */
    String fingerprint()
    {
        StringBuilder text = new StringBuilder("v1|")
                .append(recipe.recipeId()).append('|')
                .append(scale.requestedServings()).append('|')
                .append(new TreeSet<>(selection.atHomeIds())).append('|')
                .append(new TreeSet<>(selection.optionalIds())).append('|')
                .append(new TreeSet<>(selection.stapleIds()));

        required().stream()
                .filter(item -> !item.isCovered())
                .sorted(Comparator.comparing(item -> item.row().ingredientId()))
                .forEach(item ->
                {
                    text.append('|').append(item.row().ingredientId())
                            .append(':').append(item.purchaseStatus());

                    if (item.purchase() != null)
                    {
                        text.append(':')
                                .append(item.purchase().offer().productId())
                                .append(':').append(item.purchase().packages())
                                .append(':').append(item.purchase().offer()
                                        .price().stripTrailingZeros()
                                        .toPlainString());
                    }
                });

        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.toString().getBytes(StandardCharsets.UTF_8)));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    private BigDecimal coverageSum()
    {
        return required().stream().map(EvaluatedIngredient::coverage)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // Shows 100 only when it is exactly 100
    private BigDecimal percent(BigDecimal part, int decimals)
    {
        if (requiredCount() == 0)
        {
            return null;
        }

        BigDecimal whole = BigDecimal.valueOf(requiredCount());
        BigDecimal rounded = part.multiply(HUNDRED)
                .divide(whole, decimals, RoundingMode.HALF_UP);

        return part.compareTo(whole) < 0 && rounded.compareTo(HUNDRED) >= 0
                ? HUNDRED.subtract(BigDecimal.ONE.movePointLeft(decimals))
                : rounded;
    }
}
