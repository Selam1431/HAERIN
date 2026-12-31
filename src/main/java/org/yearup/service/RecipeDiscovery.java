package org.yearup.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.yearup.models.CartItem;
import org.yearup.models.ChefConstraint;
import org.yearup.models.ChefOutcome;
import org.yearup.models.CostBasis;
import org.yearup.models.DietaryTag;
import org.yearup.models.dto.ChefCriteriaDto;
import org.yearup.models.dto.ChefResponseDto.Cost;
import org.yearup.models.dto.ChefResponseDto.Costs;
import org.yearup.models.dto.ChefResponseDto.Relaxation;
import org.yearup.models.dto.ChefResponseDto.Result;
import org.yearup.models.dto.RecipeRecommendationDto;
import org.yearup.models.dto.RecommendationDetailDto.CookingStageDto;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.RecipeStepRepository;
import org.yearup.repository.ShoppingCartRepository;
import org.yearup.repository.projection.RecipeCandidate;
import org.yearup.repository.projection.RecipeStage;
import org.yearup.service.RecipeTextSearch.Relevance;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Applies the criteria to the published recipes. Everything comes from MySQL
 * in one transaction. Relevance only sorts and narrows what is allowed.
 */
@Component
class RecipeDiscovery
{
    record Discovery(
            ChefOutcome outcome,
            int totalMatches,
            List<Result> results,
            List<Relaxation> relaxations,
            // The filters matched, but the text did not.
            boolean textIgnored)
    {
        static Discovery empty(ChefOutcome outcome)
        {
            return new Discovery(outcome, 0, List.of(), List.of(), false);
        }
    }

    // One recipe, calculated in the four ways that a customer may mean
    private record Choice(
            RecipeEvaluation full,
            RecipeEvaluation withCart,
            RecipeEvaluation withConfirmed,
            RecipeEvaluation withBoth,
            CostBasis basis,
            Set<Integer> matchedIngredientIds,
            int matchedGroups)
    {
        RecipeCandidate recipe()
        {
            return full.recipe();
        }

        RecipeEvaluation forBasis()
        {
            return switch (basis)
            {
                case FULL_RECIPE -> full;
                case WITH_CART -> withCart;
                case WITH_CONFIRMED -> withConfirmed;
                case WITH_CART_AND_CONFIRMED -> withBoth;
            };
        }

        boolean usesCart()
        {
            return withCart.ingredients().stream().anyMatch(item ->
                    !item.row().staple() && item.cartQuantity().signum() > 0);
        }

        Costs costs()
        {
            return new Costs(cost(full), cost(withCart), cost(withConfirmed),
                    cost(withBoth), basis);
        }

        private static Cost cost(RecipeEvaluation evaluation)
        {
            return new Cost(evaluation.additionalCost(),
                    evaluation.missingPurchasable());
        }
    }

    private final ShoppingCartRepository shoppingCartRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeStepRepository recipeStepRepository;
    private final RecipeEvaluator recipeEvaluator;
    private final RecommendationService recommendationService;

    RecipeDiscovery(
            ShoppingCartRepository shoppingCartRepository,
            RecipeRepository recipeRepository,
            RecipeStepRepository recipeStepRepository,
            RecipeEvaluator recipeEvaluator,
            RecommendationService recommendationService)
    {
        this.shoppingCartRepository = shoppingCartRepository;
        this.recipeRepository = recipeRepository;
        this.recipeStepRepository = recipeStepRepository;
        this.recipeEvaluator = recipeEvaluator;
        this.recommendationService = recommendationService;
    }

    /**
     * Finds the recipes that pass every filter and sorts them.
     *
     * @param userId          the customer, whose cart is compared with the recipes
     * @param criteria        the filters
     * @param relevance       the text search scores; they rank and narrow the
     *                        allowed recipes, but never add one
     * @param onlyUnusedFoods {@code true} if every food the customer named is in no
     *                        recipe
     * @param limit           the highest number of results
     * @return the results; if there are none, the single changes that would help
     */
    @Transactional(readOnly = true)
    Discovery discover(
            int userId,
            ChefCriteriaDto criteria,
            Relevance relevance,
            boolean onlyUnusedFoods,
            int limit)
    {
        List<CartItem> cart = shoppingCartRepository.findByUserId(userId);

        if (criteria.useCart() && cart.isEmpty())
        {
            return Discovery.empty(ChefOutcome.CART_EMPTY);
        }

        List<RecipeCandidate> allowed = recipeRepository.findPublishedWithout(
                CriteriaDraft.hiddenTags(criteria).stream()
                        .map(DietaryTag::name).toList(),
                criteria.excludedIngredientIds());

        if (allowed.isEmpty() || onlyUnusedFoods)
        {
            return Discovery.empty(ChefOutcome.NO_MATCHES);
        }

        List<Choice> choices = calculate(allowed, cart, criteria);
        Map<ChefConstraint, Predicate<Choice>> filters = filters(criteria);
        List<Choice> matches = matching(choices, filters, null);

        if (matches.isEmpty())
        {
            return new Discovery(ChefOutcome.NO_MATCHES, 0, List.of(),
                    relaxations(choices, filters, criteria), false);
        }

        boolean textIgnored = false;

        if (relevance.isActive())
        {
            List<Choice> relevant = matches.stream()
                    .filter(choice -> relevance.scores()
                            .containsKey(choice.recipe().recipeId()))
                    .toList();
            textIgnored = relevant.isEmpty();

            // A text alone that fits nothing is a search without a result.
            if (textIgnored && !hasFilters(criteria, filters))
            {
                return Discovery.empty(ChefOutcome.NO_MATCHES);
            }

            matches = textIgnored ? matches : relevant;
        }

        return new Discovery(ChefOutcome.FOUND, matches.size(),
                toResults(matches.stream().sorted(ranking(relevance))
                        .limit(limit).toList(), relevance),
                List.of(), textIgnored);
    }

    private static boolean hasFilters(
            ChefCriteriaDto criteria,
            Map<ChefConstraint, Predicate<Choice>> filters)
    {
        return !filters.isEmpty()
                || !criteria.excludedIngredientIds().isEmpty()
                || !CriteriaDraft.hiddenTags(criteria).isEmpty();
    }

    // ==========================================
    // CALCULATION AND FILTERS
    // ==========================================

    private List<Choice> calculate(
            List<RecipeCandidate> recipes,
            List<CartItem> cart,
            ChefCriteriaDto criteria)
    {
        RecipeEvaluator.Loaded loaded = recipeEvaluator.load(recipes);
        Integer servings = criteria.servings();
        List<Integer> confirmed = criteria.confirmedIngredientIds();

        List<RecipeEvaluation> full =
                loaded.evaluateAll(List.of(), servings, List.of());
        List<RecipeEvaluation> withCart =
                loaded.evaluateAll(cart, servings, List.of());
        List<RecipeEvaluation> withConfirmed =
                loaded.evaluateAll(List.of(), servings, confirmed);
        List<RecipeEvaluation> withBoth =
                loaded.evaluateAll(cart, servings, confirmed);

        CostBasis basis = CostBasis.of(
                criteria.useCart(), !confirmed.isEmpty());
        List<Choice> choices = new ArrayList<>();

        for (int i = 0; i < recipes.size(); i++)
        {
            Set<Integer> ingredientIds = full.get(i).ingredients().stream()
                    .map(item -> item.row().ingredientId())
                    .collect(Collectors.toSet());
            Set<Integer> matched = new TreeSet<>();
            int groups = 0;

            for (var group : criteria.includedIngredients())
            {
                Set<Integer> found = new TreeSet<>(group.anyOf());
                found.retainAll(ingredientIds);
                matched.addAll(found);
                groups += found.isEmpty() ? 0 : 1;
            }

            choices.add(new Choice(full.get(i), withCart.get(i),
                    withConfirmed.get(i), withBoth.get(i), basis,
                    matched, groups));
        }

        return choices;
    }

    // The filters that may be relaxed. Exclusions and diets are not here: the
    // database query has already applied them.
    private static Map<ChefConstraint, Predicate<Choice>> filters(
            ChefCriteriaDto criteria)
    {
        Map<ChefConstraint, Predicate<Choice>> filters =
                new EnumMap<>(ChefConstraint.class);

        if (!criteria.countryIds().isEmpty()
                || !criteria.excludedCountryIds().isEmpty())
        {
            filters.put(ChefConstraint.CUISINE, choice ->
                    (criteria.countryIds().isEmpty() || criteria.countryIds()
                            .contains(choice.recipe().countryId()))
                            && !criteria.excludedCountryIds()
                            .contains(choice.recipe().countryId()));
        }

        if (criteria.maxTotalMinutes() != null)
        {
            filters.put(ChefConstraint.TIME, choice ->
                    choice.recipe().totalMinutes()
                            <= criteria.maxTotalMinutes());
        }

        if (criteria.minSpiceLevel() != null
                || criteria.maxSpiceLevel() != null)
        {
            int min = Objects.requireNonNullElse(criteria.minSpiceLevel(), 0);
            int max = Objects.requireNonNullElse(criteria.maxSpiceLevel(), 5);
            filters.put(ChefConstraint.SPICE, choice ->
                    choice.recipe().spiceLevel() >= min
                            && choice.recipe().spiceLevel() <= max);
        }

        if (!criteria.difficulties().isEmpty())
        {
            Set<String> names = criteria.difficulties().stream()
                    .map(Enum::name).collect(Collectors.toSet());
            filters.put(ChefConstraint.DIFFICULTY, choice ->
                    names.contains(choice.recipe().difficulty()));
        }

        if (!criteria.includedIngredients().isEmpty())
        {
            filters.put(ChefConstraint.INGREDIENTS, choice ->
                    choice.matchedGroups() > 0);
        }

        if (criteria.useCart())
        {
            filters.put(ChefConstraint.CART, Choice::usesCart);
        }

        if (criteria.maxBudget() != null)
        {
            // An incomplete cost could be higher, so it never fits a budget.
            filters.put(ChefConstraint.BUDGET, choice ->
                    choice.forBasis().missingPurchasable()
                            && choice.forBasis().additionalCost()
                            .compareTo(criteria.maxBudget()) <= 0);
        }

        return filters;
    }

    private static List<Choice> matching(
            List<Choice> choices,
            Map<ChefConstraint, Predicate<Choice>> filters,
            ChefConstraint skipped)
    {
        return choices.stream()
                .filter(choice -> filters.entrySet().stream()
                        .allMatch(filter -> filter.getKey() == skipped
                                || filter.getValue().test(choice)))
                .toList();
    }

    // Requested ingredients first, then the text, then the Smart Cart order
    private static Comparator<Choice> ranking(Relevance relevance)
    {
        return Comparator.comparing(Choice::matchedGroups).reversed()
                .thenComparing(Comparator.comparing((Choice choice) ->
                        relevance.scores().getOrDefault(
                                choice.recipe().recipeId(), 0.0)).reversed())
                .thenComparing(Choice::forBasis, RecipeEvaluation.RANKING);
    }

    // ==========================================
    // NO RESULT: WHAT ONE CHANGE WOULD HELP?
    // ==========================================

    private static List<Relaxation> relaxations(
            List<Choice> choices,
            Map<ChefConstraint, Predicate<Choice>> filters,
            ChefCriteriaDto criteria)
    {
        List<Relaxation> relaxations = new ArrayList<>();

        for (ChefConstraint constraint : filters.keySet())
        {
            List<Choice> found = matching(choices, filters, constraint);

            if (constraint == ChefConstraint.BUDGET)
            {
                addBudget(relaxations, found, criteria);
            }
            else if (constraint == ChefConstraint.TIME && !found.isEmpty())
            {
                int minutes = found.stream().mapToInt(choice ->
                        choice.recipe().totalMinutes()).min().getAsInt();
                add(relaxations, constraint, "Allow " + minutes + " minutes",
                        found.stream().filter(choice -> choice.recipe()
                                .totalMinutes() <= minutes).count(),
                        criteria, copy -> copy.maxTotalMinutes = minutes);
            }
            else if (!found.isEmpty())
            {
                add(relaxations, constraint, switch (constraint)
                {
                    case CUISINE -> "Look in every cuisine";
                    case SPICE -> "Allow any spice level";
                    case DIFFICULTY -> "Allow any difficulty";
                    case INGREDIENTS -> "Drop the requested ingredients";
                    default -> "Do not use the cart";
                }, found.size(), criteria, copy -> remove(copy, constraint));
            }
        }

        return relaxations;
    }

    private static void addBudget(
            List<Relaxation> relaxations,
            List<Choice> found,
            ChefCriteriaDto criteria)
    {
        List<BigDecimal> costs = found.stream().map(Choice::forBasis)
                .filter(RecipeEvaluation::missingPurchasable)
                .map(RecipeEvaluation::additionalCost).sorted().toList();

        if (!costs.isEmpty())
        {
            BigDecimal lowest = costs.getFirst();
            add(relaxations, ChefConstraint.BUDGET,
                    "Raise the budget to $" + lowest,
                    costs.stream().filter(cost ->
                            cost.compareTo(lowest) <= 0).count(),
                    criteria, copy -> copy.maxBudget = lowest);
        }
    }

    private static void remove(CriteriaDraft copy, ChefConstraint constraint)
    {
        switch (constraint)
        {
            case CUISINE ->
            {
                // An unwanted cuisine stays unwanted if that is possible.
                if (copy.countryIds.isEmpty())
                {
                    copy.excludedCountryIds.clear();
                }

                copy.countryIds.clear();
            }
            case SPICE -> copy.setSpice(null, null);
            case DIFFICULTY -> copy.difficulties.clear();
            case INGREDIENTS -> copy.includedIngredients.clear();
            default -> copy.useCart = false;
        }
    }

    private static void add(
            List<Relaxation> relaxations,
            ChefConstraint constraint,
            String label,
            long matches,
            ChefCriteriaDto criteria,
            Consumer<CriteriaDraft> change)
    {
        CriteriaDraft copy = new CriteriaDraft(criteria);
        change.accept(copy);
        relaxations.add(new Relaxation(
                constraint, label, (int) matches, copy.toDto()));
    }

    // ==========================================
    // RESULTS
    // ==========================================

    private List<Result> toResults(List<Choice> choices, Relevance relevance)
    {
        // The real cart, so that the quote works for "add missing".
        List<RecipeRecommendationDto> recommendations =
                recommendationService.toDtos(choices.stream()
                        .map(Choice::withBoth).toList(), true);
        Map<Integer, List<CookingStageDto>> stages = recipeStepRepository
                .findStagesByRecipeIds(choices.stream()
                        .map(choice -> choice.recipe().recipeId()).toList())
                .stream().collect(Collectors.groupingBy(RecipeStage::recipeId,
                        Collectors.mapping(RecipeStage::stage,
                                Collectors.toList())));
        List<Result> results = new ArrayList<>();

        for (Choice choice : choices)
        {
            int recipeId = choice.recipe().recipeId();
            results.add(new Result(
                    recommendations.get(results.size()),
                    choice.costs(),
                    List.copyOf(choice.matchedIngredientIds()),
                    relevance.isActive()
                            ? relevance.wordMatches().contains(recipeId)
                            : null,
                    stages.getOrDefault(recipeId, List.of())
            ));
        }

        return results;
    }
}
