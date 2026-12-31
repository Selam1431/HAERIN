package org.yearup.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.ChefConstraint;
import org.yearup.models.ChefOutcome;
import org.yearup.models.ClarificationReason;
import org.yearup.models.CostBasis;
import org.yearup.models.SearchMode;
import org.yearup.models.dto.ChefCriteriaDto;
import org.yearup.models.dto.ChefRequestDto;
import org.yearup.models.dto.ChefResponseDto;
import org.yearup.models.dto.ChefResponseDto.*;
import org.yearup.repository.CountryRepository;
import org.yearup.repository.IngredientRepository;
import org.yearup.service.ChefMessageParser.Parsed;
import org.yearup.service.RecipeDiscovery.Discovery;
import org.yearup.service.RecipeTextSearch.Relevance;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * AI Personal Chef: understands a message, finds recipes and explains what it
 * understood. It reads only. The customer changes the cart with the existing
 * cart operations.
 */
@Service
public class ChefService
{
    static final String COST_NOTICE =
            "Costs are for whole packages. Staples such as salt and oil are "
                    + "not included unless they are in your cart.";

    private final IngredientRepository ingredientRepository;
    private final CountryRepository countryRepository;
    private final RecipeTextSearch recipeTextSearch;
    private final RecipeDiscovery recipeDiscovery;

    public ChefService(
            IngredientRepository ingredientRepository,
            CountryRepository countryRepository,
            RecipeTextSearch recipeTextSearch,
            RecipeDiscovery recipeDiscovery)
    {
        this.ingredientRepository = ingredientRepository;
        this.countryRepository = countryRepository;
        this.recipeTextSearch = recipeTextSearch;
        this.recipeDiscovery = recipeDiscovery;
    }

    /**
     * Finds recipes for a message in everyday language, in three steps:
     *
     * <ol>
     *   <li>Fixed Java rules turn the message into exact filters.</li>
     *   <li>Words that are left over are searched by keywords and, if the AI
     *       service is available, by meaning.</li>
     *   <li>The filters are applied to the recipes in MySQL.</li>
     * </ol>
     *
     * <p>AI only affects how recipes match leftover words. Recipes, prices and
     * stock always come from the database. If a restriction is unclear, the answer
     * is a question instead of results that could be wrong.
     *
     * @param userId  the customer, whose cart is read but never changed
     * @param request the message, the filters that are already active and the
     *                number of results
     * @return the results or questions, the filters understood, and notices
     * @throws ResponseStatusException 400 if the filters contain unknown IDs or
     *         contradict each other
     */
    public ChefResponseDto discover(int userId, ChefRequestDto request)
    {
        ChefVocabulary vocabulary = new ChefVocabulary(
                ingredientRepository.findFacts(),
                countryRepository.findAllSummaries());
        validate(request.criteria(), vocabulary);

        Parsed parsed = ChefMessageParser.parse(
                request.message(), request.criteria(), vocabulary);
        List<Clarification> questions = new ArrayList<>(parsed.clarifications());

        if (questions.isEmpty() && (request.message().isEmpty()
                ? parsed.criteria().equals(ChefCriteriaDto.EMPTY)
                : !parsed.understood()))
        {
            questions.add(new Clarification(
                    ClarificationReason.NOTHING_UNDERSTOOD, null,
                    "What are you in the mood for? You can name a cuisine, "
                            + "ingredients, a budget or a cooking time.",
                    List.of(ChefMessageParser.cuisineOptions(
                            vocabulary, parsed.criteria()))));
        }

        // Results that miss a restriction could be wrong, so ask first.
        if (!questions.isEmpty())
        {
            return respond(vocabulary, parsed, questions, Relevance.NONE,
                    Discovery.empty(ChefOutcome.CLARIFICATION_NEEDED));
        }

        ChefCriteriaDto criteria = parsed.criteria();
        Relevance relevance = recipeTextSearch.search(criteria.searchText());
        boolean onlyUnusedFoods = !parsed.wantedUnusedFoods().isEmpty()
                && criteria.includedIngredients().isEmpty();

        return respond(vocabulary, parsed, questions, relevance,
                recipeDiscovery.discover(userId, criteria, relevance,
                        onlyUnusedFoods, request.limit()));
    }

    // ==========================================
    // VALIDATION
    // ==========================================

    private static void validate(
            ChefCriteriaDto criteria, ChefVocabulary vocabulary)
    {
        reject("Unknown countries: ", vocabulary.unknownCountries(
                Stream.concat(criteria.countryIds().stream(),
                        criteria.excludedCountryIds().stream()).toList()));
        reject("Unknown ingredients: ", vocabulary.unknownIngredients(
                Stream.of(criteria.includedIngredients().stream()
                                        .flatMap(group -> group.anyOf().stream()),
                                criteria.excludedIngredientIds().stream(),
                                criteria.confirmedIngredientIds().stream())
                        .flatMap(ids -> ids).toList()));

        if (criteria.minSpiceLevel() != null && criteria.maxSpiceLevel() != null
                && criteria.minSpiceLevel() > criteria.maxSpiceLevel())
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The lowest spice level is above the highest");
        }
    }

    private static void reject(String message, Set<Integer> unknown)
    {
        if (!unknown.isEmpty())
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    message + unknown.stream().map(String::valueOf)
                            .collect(Collectors.joining(", ")));
        }
    }

    // ==========================================
    // RESPONSE
    // ==========================================

    private static ChefResponseDto respond(
            ChefVocabulary vocabulary,
            Parsed parsed,
            List<Clarification> questions,
            Relevance relevance,
            Discovery discovery)
    {
        return new ChefResponseDto(
                discovery.outcome(),
                parsed.criteria(),
                describe(parsed.criteria(), vocabulary),
                questions,
                discovery.totalMatches(),
                discovery.results(),
                discovery.relaxations(),
                parsed.possiblyAtHome().stream()
                        .filter(id -> !parsed.criteria()
                                .confirmedIngredientIds().contains(id))
                        .map(id -> new IngredientReference(
                                id, vocabulary.ingredientName(id)))
                        .toList(),
                new Search(relevance.mode(), relevance.fallbackReason()),
                notices(parsed, relevance, discovery)
        );
    }

    private static List<String> notices(
            Parsed parsed, Relevance relevance, Discovery discovery)
    {
        List<String> notices = new ArrayList<>();

        if (parsed.allergyMentioned())
        {
            notices.add("You mentioned an allergy or intolerance. I can hide "
                    + "recipes with matching tags, but I cannot tell you "
                    + "that a recipe is safe for you.");
        }

        notices.add(RecommendationService.ALLERGY_NOTICE);

        if (!parsed.unusedFoods().isEmpty())
        {
            notices.add("None of our recipes lists: "
                    + String.join(", ", parsed.unusedFoods()) + ".");
        }

        if (discovery.outcome() == ChefOutcome.FOUND)
        {
            notices.add(COST_NOTICE);
            notices.add(RecommendationService.SEPARATE_RECIPES_NOTICE);
            notices.add(RecommendationService.FOOD_SAFETY_NOTICE);

            if (discovery.textIgnored())
            {
                notices.add("Nothing matched \"" + parsed.criteria().searchText()
                        + "\". These recipes match your other wishes.");
            }
            else if (discovery.results().stream().anyMatch(result ->
                    Boolean.FALSE.equals(result.matchesSearchWords())))
            {
                notices.add("Some results are only similar to \""
                        + parsed.criteria().searchText()
                        + "\" and do not contain these words.");
            }
        }

        if (relevance.mode() == SearchMode.KEYWORDS)
        {
            notices.add("Smart search is not available right now. I compared "
                    + "keywords only.");
        }

        return notices;
    }

    // Shows the customer every filter that is active, so nothing is hidden.
    private static List<Understood> describe(
            ChefCriteriaDto criteria, ChefVocabulary vocabulary)
    {
        List<Understood> labels = new ArrayList<>();

        if (!criteria.countryIds().isEmpty())
        {
            add(labels, ChefConstraint.CUISINE, "Cuisine: "
                    + cuisines(criteria.countryIds(), vocabulary));
        }

        if (!criteria.excludedCountryIds().isEmpty())
        {
            add(labels, ChefConstraint.CUISINE, "Not: "
                    + cuisines(criteria.excludedCountryIds(), vocabulary));
        }

        if (criteria.maxBudget() != null)
        {
            add(labels, ChefConstraint.BUDGET, "Up to $"
                    + criteria.maxBudget().setScale(2) + " "
                    + switch (CostBasis.of(criteria.useCart(),
                            !criteria.confirmedIngredientIds().isEmpty()))
                    {
                        case FULL_RECIPE -> "for the full recipe";
                        case WITH_CART -> "on top of your cart";
                        case WITH_CONFIRMED -> "on top of what you have at home";
                        case WITH_CART_AND_CONFIRMED ->
                                "on top of your cart and what you have at home";
                    });
        }

        if (criteria.maxTotalMinutes() != null)
        {
            add(labels, ChefConstraint.TIME,
                    "Up to " + criteria.maxTotalMinutes() + " minutes");
        }

        if (criteria.servings() != null)
        {
            add(labels, ChefConstraint.SERVINGS,
                    "Servings: " + criteria.servings());
        }

        for (var group : criteria.includedIngredients())
        {
            add(labels, ChefConstraint.INGREDIENTS, "With "
                    + ingredients(group.anyOf(), vocabulary, " or "));
        }

        if (!criteria.excludedIngredientIds().isEmpty())
        {
            add(labels, ChefConstraint.EXCLUSIONS, "Without " + ingredients(
                    criteria.excludedIngredientIds(), vocabulary, ", "));
        }

        if (!criteria.excludedTags().isEmpty())
        {
            add(labels, ChefConstraint.EXCLUSIONS, "Hides recipes tagged "
                    + criteria.excludedTags().stream().map(Enum::name)
                            .collect(Collectors.joining(", ")));
        }

        criteria.diets().forEach(diet -> add(labels, ChefConstraint.DIET,
                "Diet: " + diet.name().toLowerCase(Locale.ROOT)));

        if (criteria.minSpiceLevel() != null
                || criteria.maxSpiceLevel() != null)
        {
            add(labels, ChefConstraint.SPICE, "Spice level "
                    + Objects.requireNonNullElse(criteria.minSpiceLevel(), 0)
                    + " to "
                    + Objects.requireNonNullElse(criteria.maxSpiceLevel(), 5)
                    + " of 5");
        }

        if (!criteria.difficulties().isEmpty())
        {
            add(labels, ChefConstraint.DIFFICULTY, "Difficulty: "
                    + criteria.difficulties().stream()
                            .map(item -> item.name().toLowerCase(Locale.ROOT))
                            .collect(Collectors.joining(" or ")));
        }

        if (criteria.useCart())
        {
            add(labels, ChefConstraint.CART, "Uses your cart");
        }

        if (!criteria.confirmedIngredientIds().isEmpty())
        {
            add(labels, ChefConstraint.CONFIRMED_INGREDIENTS, "At home: "
                    + ingredients(criteria.confirmedIngredientIds(),
                            vocabulary, ", "));
        }

        if (criteria.searchText() != null)
        {
            add(labels, ChefConstraint.TEXT,
                    "Similar to: " + criteria.searchText());
        }

        return labels;
    }

    private static void add(
            List<Understood> labels, ChefConstraint constraint, String label)
    {
        labels.add(new Understood(constraint, label));
    }

    private static String cuisines(
            List<Integer> countryIds, ChefVocabulary vocabulary)
    {
        return countryIds.stream().map(vocabulary::cuisineName)
                .collect(Collectors.joining(", "));
    }

    private static String ingredients(
            List<Integer> ids, ChefVocabulary vocabulary, String separator)
    {
        return ids.stream().map(vocabulary::ingredientName)
                .collect(Collectors.joining(separator));
    }
}
