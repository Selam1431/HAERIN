package org.yearup.service;

import org.springframework.stereotype.Component;
import org.yearup.models.CartItem;
import org.yearup.repository.ProductPackageRepository;
import org.yearup.repository.RecipeIngredientRepository;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeCandidate;
import org.yearup.repository.projection.RecipeIngredientRow;
import org.yearup.repository.projection.RecipeLine;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Loads what is needed to compare recipes with a cart. Two queries, however
 * many recipes there are. The calculation itself is in RecipeEvaluation.
 */
@Component
class RecipeEvaluator
{
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final ProductPackageRepository productPackageRepository;

    RecipeEvaluator(
            RecipeIngredientRepository recipeIngredientRepository,
            ProductPackageRepository productPackageRepository)
    {
        this.recipeIngredientRepository = recipeIngredientRepository;
        this.productPackageRepository = productPackageRepository;
    }

    // One recipe. Rejects choices that do not fit it.
    RecipeEvaluation evaluate(
            RecipeCandidate recipe,
            List<CartItem> cartItems,
            Integer servings,
            IngredientSelection selection)
    {
        return evaluate(List.of(recipe), cartItems, servings, rows ->
        {
            selection.validate(rows, "confirmed");
            return selection;
        }).getFirst();
    }

    // Several recipes. Each one uses only the confirmations that concern it.
    List<RecipeEvaluation> evaluateAll(
            List<RecipeCandidate> recipes,
            List<CartItem> cartItems,
            Integer servings,
            List<Integer> confirmedIngredientIds)
    {
        return load(recipes).evaluateAll(
                cartItems, servings, confirmedIngredientIds);
    }

    private List<RecipeEvaluation> evaluate(
            List<RecipeCandidate> recipes,
            List<CartItem> cartItems,
            Integer servings,
            Function<List<RecipeIngredientRow>, IngredientSelection> selector)
    {
        return load(recipes).evaluate(cartItems, servings, selector);
    }

    // Reads the ingredients and offers once, so that the same recipes can be
    // calculated in several ways without more queries.
    Loaded load(List<RecipeCandidate> recipes)
    {
        Map<Integer, List<RecipeIngredientRow>> rowsByRecipe =
                recipeIngredientRepository.findLinesByRecipeIds(recipes.stream()
                                .map(RecipeCandidate::recipeId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(
                                RecipeLine::recipeId,
                                Collectors.mapping(RecipeLine::ingredient,
                                        Collectors.toList())
                        ));

        Set<Integer> ingredientIds = rowsByRecipe.values().stream()
                .flatMap(List::stream)
                .map(RecipeIngredientRow::ingredientId)
                .collect(Collectors.toCollection(TreeSet::new));

        Map<Integer, List<ProductOffer>> offers = ingredientIds.isEmpty()
                ? Map.of()
                : productPackageRepository
                        .findOffersByIngredientIds(ingredientIds).stream()
                        .collect(Collectors.groupingBy(
                                ProductOffer::ingredientId));

        return new Loaded(recipes, rowsByRecipe, offers);
    }

    record Loaded(
            List<RecipeCandidate> recipes,
            Map<Integer, List<RecipeIngredientRow>> rowsByRecipe,
            Map<Integer, List<ProductOffer>> offers)
    {
        // Each recipe uses only the confirmations that concern it.
        List<RecipeEvaluation> evaluateAll(
                List<CartItem> cartItems,
                Integer servings,
                List<Integer> confirmedIngredientIds)
        {
            return evaluate(cartItems, servings, rows ->
            {
                Set<Integer> relevant = new TreeSet<>(confirmedIngredientIds);
                relevant.retainAll(rows.stream()
                        .map(RecipeIngredientRow::ingredientId).toList());
                return IngredientSelection.of(relevant, null, null);
            });
        }

        private List<RecipeEvaluation> evaluate(
                List<CartItem> cartItems,
                Integer servings,
                Function<List<RecipeIngredientRow>,
                        IngredientSelection> selector)
        {
            Map<Integer, Integer> cartQuantities = cartItems.stream()
                    .collect(Collectors.toMap(
                            CartItem::getProductId,
                            CartItem::getQuantity
                    ));

            return recipes.stream().map(recipe ->
            {
                List<RecipeIngredientRow> rows = rowsByRecipe
                        .getOrDefault(recipe.recipeId(), List.of());
                IngredientSelection selection = selector.apply(rows);
                RecipeScale scale =
                        RecipeScale.of(servings, recipe.servings());

                return new RecipeEvaluation(recipe, scale, selection,
                        rows.stream().map(row -> EvaluatedIngredient.of(
                                row,
                                offers.getOrDefault(
                                        row.ingredientId(), List.of()),
                                cartQuantities,
                                selection,
                                scale
                        )).toList());
            }).toList();
        }
    }
}
