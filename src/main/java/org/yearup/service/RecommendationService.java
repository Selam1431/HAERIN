package org.yearup.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.CartItem;
import org.yearup.models.RecommendationOutcome;
import org.yearup.models.dto.MediaAssetDto;
import org.yearup.models.dto.RecipeRecommendationDto;
import org.yearup.models.dto.RecipeRecommendationDto.*;
import org.yearup.models.dto.RecipeSelectionDto;
import org.yearup.models.dto.RecommendationDetailDto;
import org.yearup.models.dto.RecommendationFilterDto;
import org.yearup.models.dto.RecommendationsDto;
import org.yearup.models.dto.VisualDto;
import org.yearup.repository.IngredientRepository;
import org.yearup.repository.MediaAssetRepository;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.RecipeStepRepository;
import org.yearup.repository.ShoppingCartRepository;
import org.yearup.repository.projection.OwnedMedia;
import org.yearup.repository.projection.RecipeCandidate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Smart AI Cart: compares published recipes with the customer's cart.
 * Everything here is calculated. No AI service is involved.
 */
@Service
@Transactional(readOnly = true)
public class RecommendationService
{
    static final String ALLERGY_NOTICE =
            "Ingredient tags are a guide only and may be incomplete. Always "
                    + "check product labels. We cannot guarantee that any "
                    + "recipe is free from allergens.";
    static final String SEPARATE_RECIPES_NOTICE =
            "Each recipe is compared with your cart on its own. Cooking "
                    + "several may need more than the amounts shown.";
    static final String FOOD_SAFETY_NOTICE =
            "Wash hands and surfaces after touching raw meat or eggs. Use a "
                    + "food thermometer: 74 C / 165 F for poultry, "
                    + "71 C / 160 F for ground meat. Refrigerate leftovers "
                    + "within 2 hours and reheat them to 74 C / 165 F.";

    private final ShoppingCartRepository shoppingCartRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeStepRepository recipeStepRepository;
    private final IngredientRepository ingredientRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final RecipeEvaluator recipeEvaluator;

    public RecommendationService(
            ShoppingCartRepository shoppingCartRepository,
            RecipeRepository recipeRepository,
            RecipeStepRepository recipeStepRepository,
            IngredientRepository ingredientRepository,
            MediaAssetRepository mediaAssetRepository,
            RecipeEvaluator recipeEvaluator)
    {
        this.shoppingCartRepository = shoppingCartRepository;
        this.recipeRepository = recipeRepository;
        this.recipeStepRepository = recipeStepRepository;
        this.ingredientRepository = ingredientRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.recipeEvaluator = recipeEvaluator;
    }

    /**
     * Ranks the recipes that use something from the cart. Recipes whose missing
     * ingredients can all be bought come first, then those with the larger share of
     * covered ingredients. The covered amounts, the cost and the recipe ID decide
     * remaining ties.
     *
     * @param userId the customer
     * @param filter the servings, tags to hide, ingredients at home and the number
     *               of results
     * @return the best recipes, or the outcome {@code CART_EMPTY} or
     *         {@code NO_MATCHES} without results
     * @throws ResponseStatusException 400 if a confirmed ingredient is unknown
     */
    public RecommendationsDto recommend(
            int userId, RecommendationFilterDto filter)
    {
        rejectUnknownIngredients(filter.confirmedIngredientIds());

        List<CartItem> cartItems = shoppingCartRepository.findByUserId(userId);

        if (cartItems.isEmpty())
        {
            return toResponse(RecommendationOutcome.CART_EMPTY, List.of(), 0);
        }

        List<RecipeCandidate> candidates = recipeRepository.findCandidates(
                cartItems.stream().map(CartItem::getProductId).toList(),
                filter.excludeTags().stream().distinct()
                        .map(Enum::name).toList());

        if (candidates.isEmpty())
        {
            return toResponse(RecommendationOutcome.NO_MATCHES, List.of(), 0);
        }

        // A recipe without required ingredients has nothing to match.
        List<RecipeEvaluation> ranked = recipeEvaluator.evaluateAll(candidates,
                        cartItems, filter.servings(),
                        filter.confirmedIngredientIds())
                .stream()
                .filter(evaluation -> evaluation.requiredCount() > 0)
                .sorted(RecipeEvaluation.RANKING)
                .toList();

        return toResponse(
                ranked.isEmpty()
                        ? RecommendationOutcome.NO_MATCHES
                        : RecommendationOutcome.FOUND,
                ranked.stream().limit(filter.limit()).toList(),
                ranked.size()
        );
    }

    /**
     * Compares one recipe with the cart and adds its cooking stages.
     *
     * @param userId    the customer
     * @param recipeId  the recipe
     * @param selection the servings and ingredient choices
     * @return the comparison, the cooking stages and the safety notices
     * @throws ResponseStatusException 404 if the recipe is missing or unpublished,
     *         or 400 if the choices do not fit the recipe
     */
    public RecommendationDetailDto getRecommendation(
            int userId, int recipeId, RecipeSelectionDto selection)
    {
        RecipeEvaluation evaluation = evaluate(userId, recipeId, selection);

        return new RecommendationDetailDto(
                toDtos(List.of(evaluation), false).getFirst(),
                recipeStepRepository.findStagesByRecipeId(recipeId),
                List.of(ALLERGY_NOTICE, FOOD_SAFETY_NOTICE)
        );
    }

    RecipeEvaluation evaluate(
            int userId, int recipeId, RecipeSelectionDto selection)
    {
        // Identical for missing and unpublished recipes, so drafts stay secret.
        RecipeCandidate recipe = recipeRepository
                .findPublishedCandidate(recipeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Recipe not found"
                ));

        return recipeEvaluator.evaluate(
                recipe,
                shoppingCartRepository.findByUserId(userId),
                selection.servings(),
                IngredientSelection.of(
                        selection.confirmedIngredientIds(),
                        selection.includedOptionalIngredientIds(),
                        selection.includedStapleIngredientIds())
        );
    }

    void rejectUnknownIngredients(Collection<Integer> ingredientIds)
    {
        if (ingredientIds.isEmpty())
        {
            return;
        }

        Set<Integer> unknown = new TreeSet<>(ingredientIds);
        ingredientRepository.findExistingIds(ingredientIds)
                .forEach(unknown::remove);

        if (!unknown.isEmpty())
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unknown ingredients: " + unknown.stream()
                            .map(String::valueOf)
                            .collect(Collectors.joining(", "))
            );
        }
    }

    private RecommendationsDto toResponse(
            RecommendationOutcome outcome,
            List<RecipeEvaluation> evaluations,
            int totalMatches)
    {
        return new RecommendationsDto(outcome, totalMatches,
                toDtos(evaluations, true),
                List.of(ALLERGY_NOTICE, SEPARATE_RECIPES_NOTICE));
    }

    List<RecipeRecommendationDto> toDtos(
            List<RecipeEvaluation> evaluations, boolean ranked)
    {
        if (evaluations.isEmpty())
        {
            return List.of();
        }

        List<OwnedMedia> media = findMedia(evaluations);
        List<RecipeRecommendationDto> results = new ArrayList<>();

        for (RecipeEvaluation evaluation : evaluations)
        {
            results.add(toDto(evaluation,
                    ranked ? results.size() + 1 : null, media));
        }

        return results;
    }

    private List<OwnedMedia> findMedia(List<RecipeEvaluation> evaluations)
    {
        return mediaAssetRepository.findReadyByOwners(
                evaluations.stream()
                        .map(item -> item.recipe().recipeId()).toList(),
                evaluations.stream()
                        .flatMap(item -> item.ingredients().stream())
                        .filter(item -> item.purchase() != null)
                        .map(item -> item.purchase().offer().productId())
                        .distinct().toList(),
                evaluations.stream()
                        .map(item -> item.recipe().countryId())
                        .distinct().toList()
        );
    }

    private RecipeRecommendationDto toDto(
            RecipeEvaluation evaluation, Integer rank, List<OwnedMedia> media)
    {
        RecipeCandidate recipe = evaluation.recipe();

        return new RecipeRecommendationDto(
                rank,
                new RecipeReference(
                        recipe.recipeId(),
                        recipe.slug(),
                        recipe.name(),
                        recipe.localName(),
                        recipe.servings(),
                        recipe.totalMinutes(),
                        recipe.difficulty(),
                        recipe.spiceLevel(),
                        visual("recipe-" + recipe.slug(), media,
                                OwnedMedia::recipeId, recipe.recipeId())
                ),
                new CountryReference(
                        recipe.countryId(),
                        recipe.isoCode(),
                        recipe.countryName(),
                        recipe.cuisineName(),
                        visual("country-" + recipe.isoCode(), media,
                                OwnedMedia::countryId, recipe.countryId())
                ),
                evaluation.scale().requestedServings(),
                new Match(
                        evaluation.coveredCount(),
                        evaluation.requiredCount(),
                        evaluation.matchPercent(),
                        evaluation.quantityCoveragePercent()
                ),
                new Readiness(
                        evaluation.requiredInCart(),
                        evaluation.missingPurchasable(),
                        evaluation.confirmedAtHome()
                ),
                evaluation.additionalCost(),
                evaluation.fingerprint(),
                evaluation.ingredients().stream()
                        .map(item -> toDto(item, evaluation.scale(), media))
                        .toList(),
                RecipeExplanation.of(evaluation).defaultText()
        );
    }

    private IngredientMatch toDto(
            EvaluatedIngredient item, RecipeScale scale, List<OwnedMedia> media)
    {
        int ingredientId = item.row().ingredientId();
        PackagePurchase purchase = item.purchase();

        return new IngredientMatch(
                ingredientId,
                item.row().name(),
                item.row().preparation(),
                item.row().optional(),
                item.row().staple(),
                item.required(),
                item.coverageStatus(),
                item.row().baseUnit(),
                scale.quantity(item.row().requiredQuantity()),
                item.cartQuantity(),
                item.missingQuantity(),
                item.purchaseStatus(),
                purchase == null ? null : new PurchaseOption(
                        purchase.offer().productId(),
                        purchase.offer().productName(),
                        purchase.offer().packageQuantity(),
                        purchase.packages(),
                        purchase.offer().price(),
                        purchase.lineTotal(),
                        visual("product-" + purchase.offer().productId(), media,
                                OwnedMedia::productId,
                                purchase.offer().productId())
                ),
                item.cartExceedsStock(),
                // The schema has no ingredient media, so only the key helps.
                VisualDto.of("ingredient-" + ingredientId, List.of())
        );
    }

    private VisualDto visual(
            String key,
            List<OwnedMedia> media,
            Function<OwnedMedia, Integer> owner,
            int ownerId)
    {
        List<MediaAssetDto> assets = media.stream()
                .filter(item -> Integer.valueOf(ownerId)
                        .equals(owner.apply(item)))
                .map(OwnedMedia::asset)
                .toList();

        return VisualDto.of(key, assets);
    }
}
