package org.yearup.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.RecipeSort;
import org.yearup.models.dto.ChefResponseDto.IngredientReference;
import org.yearup.models.dto.SubstitutionsDto;
import org.yearup.models.dto.IngredientProductDto;
import org.yearup.models.dto.PageResponseDto;
import org.yearup.models.dto.RecipeDetailDto;
import org.yearup.models.dto.RecipeFilterDto;
import org.yearup.models.dto.RecipeIngredientDto;
import org.yearup.models.dto.RecipeIngredientsDto;
import org.yearup.models.dto.RecipePageRequestDto;
import org.yearup.models.dto.RecipeStepsDto;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.repository.CountryRepository;
import org.yearup.repository.MediaAssetRepository;
import org.yearup.repository.ProductPackageRepository;
import org.yearup.repository.RecipeIngredientRepository;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.RecipeStepRepository;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeDetailRow;
import org.yearup.repository.projection.RecipeHeader;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class RecipeService
{
    private static final RecipeFilterDto NO_FILTER =
            new RecipeFilterDto(null, null, null, null, null, null, null);

    private final RecipeRepository recipeRepository;
    private final CountryRepository countryRepository;
    private final MediaAssetRepository mediaAssetRepository;
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final ProductPackageRepository productPackageRepository;
    private final RecipeStepRepository recipeStepRepository;

    public RecipeService(
            RecipeRepository recipeRepository,
            CountryRepository countryRepository,
            MediaAssetRepository mediaAssetRepository,
            RecipeIngredientRepository recipeIngredientRepository,
            ProductPackageRepository productPackageRepository,
            RecipeStepRepository recipeStepRepository)
    {
        this.recipeRepository = recipeRepository;
        this.countryRepository = countryRepository;
        this.mediaAssetRepository = mediaAssetRepository;
        this.recipeIngredientRepository = recipeIngredientRepository;
        this.productPackageRepository = productPackageRepository;
        this.recipeStepRepository = recipeStepRepository;
    }

    public PageResponseDto<RecipeSummaryDto> search(
            RecipeFilterDto filter, RecipePageRequestDto pageRequest)
    {
        List<String> excludedTags = filter.excludeTags() == null
                ? List.of()
                : filter.excludeTags().stream().distinct().map(Enum::name).toList();

        return PageResponseDto.from(recipeRepository.searchPublished(
                toLikePattern(normalize(filter.search())),
                filter.countryId(),
                normalize(filter.cuisine()),
                filter.difficulty() == null ? null : filter.difficulty().name(),
                filter.maxSpiceLevel(),
                filter.maxTotalMinutes(),
                excludedTags,
                toPageable(pageRequest)
        ));
    }

    public PageResponseDto<RecipeSummaryDto> getByCountry(
            int countryId, RecipePageRequestDto pageRequest)
    {
        // Tells an unknown country (404) from one without recipes (empty page)
        if (!countryRepository.existsById(countryId))
        {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Country not found"
            );
        }

        return search(NO_FILTER.withCountryId(countryId), pageRequest);
    }

    public RecipeDetailDto getRecipe(int recipeId)
    {
        RecipeDetailRow recipe = recipeRepository.findPublishedDetail(recipeId)
                .orElseThrow(this::recipeNotFound);

        return new RecipeDetailDto(
                recipe.recipeId(),
                recipe.slug(),
                recipe.name(),
                recipe.localName(),
                recipe.description(),
                recipe.story(),
                recipe.servings(),
                recipe.prepMinutes(),
                recipe.cookMinutes(),
                recipe.restMinutes(),
                recipe.prepMinutes() + recipe.cookMinutes()
                        + recipe.restMinutes(),
                recipe.difficulty(),
                recipe.spiceLevel(),
                new RecipeDetailDto.CountryReference(
                        recipe.countryId(),
                        recipe.isoCode(),
                        recipe.countryName(),
                        recipe.cuisineName()
                ),
                recipeRepository.findIngredientTags(recipeId),
                mediaAssetRepository.findReadyByRecipeId(recipeId)
        );
    }

    public RecipeIngredientsDto getIngredients(int recipeId)
    {
        RecipeHeader recipe = findPublishedHeader(recipeId);

        List<RecipeIngredientRow> rows =
                recipeIngredientRepository.findRowsByRecipeId(recipeId);

        Map<Integer, List<IngredientProductDto>> products =
                findProducts(rows);

        List<RecipeIngredientDto> ingredients = rows.stream()
                .map(row -> new RecipeIngredientDto(
                        row.ingredientId(),
                        row.name(),
                        row.displayQuantity(),
                        row.displayUnit(),
                        row.requiredQuantity(),
                        row.baseUnit(),
                        row.preparation(),
                        row.optional(),
                        row.staple(),
                        products.getOrDefault(row.ingredientId(), List.of())
                ))
                .toList();

        return new RecipeIngredientsDto(
                recipe.recipeId(),
                recipe.name(),
                recipe.servings(),
                ingredients
        );
    }

    public RecipeStepsDto getSteps(int recipeId)
    {
        RecipeHeader recipe = findPublishedHeader(recipeId);

        return new RecipeStepsDto(
                recipe.recipeId(),
                recipe.name(),
                recipeStepRepository.findStepsByRecipeId(recipeId)
        );
    }

    /**
     * No table holds verified substitutions, and similar ingredients are not
     * substitutes. So this says honestly that nothing is verified.
     */
    public SubstitutionsDto getSubstitutions(int recipeId)
    {
        RecipeHeader recipe = findPublishedHeader(recipeId);

        return new SubstitutionsDto(
                recipe.recipeId(),
                recipe.name(),
                SubstitutionsDto.Status.NO_VERIFIED_DATA,
                recipeIngredientRepository.findRowsByRecipeId(recipeId)
                        .stream()
                        .map(row -> new IngredientReference(
                                row.ingredientId(), row.name()))
                        .toList(),
                "We do not have verified substitutions for this recipe yet."
        );
    }

    // One query for all ingredients, grouped by ingredient ID
    private Map<Integer, List<IngredientProductDto>> findProducts(
            List<RecipeIngredientRow> rows)
    {
        if (rows.isEmpty())
        {
            return Map.of();
        }

        Map<Integer, String> units = rows.stream().collect(Collectors.toMap(
                RecipeIngredientRow::ingredientId,
                RecipeIngredientRow::baseUnit
        ));

        return productPackageRepository
                .findOffersByIngredientIds(units.keySet())
                .stream()
                .collect(Collectors.groupingBy(
                        ProductOffer::ingredientId,
                        Collectors.mapping(
                                offer -> new IngredientProductDto(
                                        offer.productId(),
                                        offer.productName(),
                                        offer.price(),
                                        offer.packageQuantity(),
                                        units.get(offer.ingredientId()),
                                        offer.stock() > 0,
                                        offer.imageUrl()
                                ),
                                Collectors.toList()
                        )
                ));
    }

    private RecipeHeader findPublishedHeader(int recipeId)
    {
        return recipeRepository.findPublishedHeader(recipeId)
                .orElseThrow(this::recipeNotFound);
    }

    // Identical for missing and unpublished recipes, so drafts stay secret.
    private ResponseStatusException recipeNotFound()
    {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Recipe not found"
        );
    }

    private Pageable toPageable(RecipePageRequestDto request)
    {
        RecipeSort sort = RecipeSort.fromParameter(request.sort())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Sort must be name, totalMinutes or spiceLevel"
                ));

        return PageRequest.of(
                request.page(),
                request.size(),
                sort.toSort(Sort.Direction.fromString(request.direction()))
        );
    }

    // Blank text means "no filter".
    private String normalize(String text)
    {
        return text == null || text.isBlank()
                ? null
                : text.trim().toLowerCase(Locale.ROOT);
    }

    // Escape LIKE wildcards so "100%" matches only the literal text.
    private String toLikePattern(String text)
    {
        if (text == null)
        {
            return null;
        }

        String literal = text
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");

        return "%" + literal + "%";
    }
}
