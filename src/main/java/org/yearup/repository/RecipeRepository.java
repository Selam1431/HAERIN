package org.yearup.repository;

import org.yearup.repository.projection.RecipeText;
import org.yearup.repository.projection.RecipeCandidate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.yearup.models.Recipe;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.repository.projection.RecipeDetailRow;
import org.yearup.repository.projection.RecipeHeader;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

// Hidden recipes must never leak: every query that returns recipe data filters
// on published. Look a recipe up here before reading its tags or child rows.
@Repository
public interface RecipeRepository extends JpaRepository<Recipe, Integer>
{
    // Shared by the page query and its count query. A null filter is ignored.
    // LOWER keeps the search case-insensitive on every database.
    String FILTERED_RECIPES = """
            FROM Recipe r
            JOIN Country c ON c.countryId = r.countryId
            WHERE r.published = true
              AND (:countryId IS NULL OR r.countryId = :countryId)
              AND (:cuisine IS NULL OR LOWER(c.cuisineName) = :cuisine)
              AND (:difficulty IS NULL OR r.difficulty = :difficulty)
              AND (:maxSpiceLevel IS NULL OR r.spiceLevel <= :maxSpiceLevel)
              AND (:maxTotalMinutes IS NULL
                   OR r.prepMinutes + r.cookMinutes + r.restMinutes
                      <= :maxTotalMinutes)
              AND (:searchPattern IS NULL
                   OR LOWER(r.name) LIKE :searchPattern ESCAPE '!'
                   OR LOWER(r.localName) LIKE :searchPattern ESCAPE '!'
                   OR LOWER(r.description) LIKE :searchPattern ESCAPE '!'
                   OR LOWER(c.name) LIKE :searchPattern ESCAPE '!'
                   OR LOWER(c.cuisineName) LIKE :searchPattern ESCAPE '!')
              AND NOT EXISTS (
                   SELECT 1
                   FROM RecipeIngredient ri
                   JOIN IngredientTag t ON t.ingredientId = ri.ingredientId
                   WHERE ri.recipeId = r.recipeId AND t.tag IN :excludedTags)
            """;

    @Query(value = """
            SELECT new org.yearup.models.dto.RecipeSummaryDto(
                r.recipeId, r.slug, r.name, r.localName, r.description,
                c.countryId, c.name, c.cuisineName, r.servings,
                r.prepMinutes + r.cookMinutes + r.restMinutes,
                r.difficulty, r.spiceLevel)
            """ + FILTERED_RECIPES,
            countQuery = "SELECT COUNT(r) " + FILTERED_RECIPES)
    Page<RecipeSummaryDto> searchPublished(
            @Param("searchPattern") String searchPattern,
            @Param("countryId") Integer countryId,
            @Param("cuisine") String cuisine,
            @Param("difficulty") String difficulty,
            @Param("maxSpiceLevel") Integer maxSpiceLevel,
            @Param("maxTotalMinutes") Integer maxTotalMinutes,
            @Param("excludedTags") Collection<String> excludedTags,
            Pageable pageable);

    @Query("""
            SELECT new org.yearup.repository.projection.RecipeDetailRow(
                r.recipeId, r.slug, r.name, r.localName, r.description,
                r.story, r.servings, r.prepMinutes, r.cookMinutes,
                r.restMinutes, r.difficulty, r.spiceLevel,
                c.countryId, c.isoCode, c.name, c.cuisineName)
            FROM Recipe r
            JOIN Country c ON c.countryId = r.countryId
            WHERE r.recipeId = :recipeId AND r.published = true
            """)
    Optional<RecipeDetailRow> findPublishedDetail(
            @Param("recipeId") int recipeId);

    // A recipe carries every tag of its ingredients.
    @Query("""
            SELECT DISTINCT t.tag
            FROM RecipeIngredient ri
            JOIN IngredientTag t ON t.ingredientId = ri.ingredientId
            WHERE ri.recipeId = :recipeId
            ORDER BY t.tag
            """)
    List<String> findIngredientTags(@Param("recipeId") int recipeId);

    // Enough to check visibility and scale quantities, without the long texts
    @Query("""
            SELECT new org.yearup.repository.projection.RecipeHeader(
                r.recipeId, r.name, r.servings)
            FROM Recipe r
            WHERE r.recipeId = :recipeId AND r.published = true
            """)
    Optional<RecipeHeader> findPublishedHeader(
            @Param("recipeId") int recipeId);

    // Recipes that use at least one non-staple ingredient supplied by these
    // products and carry none of the tags
    @Query("""
            SELECT new org.yearup.repository.projection.RecipeCandidate(
                r.recipeId, r.slug, r.name, r.localName, r.servings,
                r.prepMinutes + r.cookMinutes + r.restMinutes,
                r.difficulty, r.spiceLevel,
                c.countryId, c.isoCode, c.name, c.cuisineName)
            FROM Recipe r
            JOIN Country c ON c.countryId = r.countryId
            WHERE r.published = true
              AND EXISTS (
                   SELECT 1
                   FROM RecipeIngredient ri
                   JOIN Ingredient i ON i.ingredientId = ri.ingredientId
                   JOIN ProductPackage pp ON pp.ingredientId = ri.ingredientId
                   WHERE ri.recipeId = r.recipeId AND i.staple = false
                     AND pp.productId IN :productIds)
              AND NOT EXISTS (
                   SELECT 1
                   FROM RecipeIngredient ri
                   JOIN IngredientTag t ON t.ingredientId = ri.ingredientId
                   WHERE ri.recipeId = r.recipeId AND t.tag IN :excludedTags)
            ORDER BY r.recipeId
            """)
    List<RecipeCandidate> findCandidates(
            @Param("productIds") Collection<Integer> productIds,
            @Param("excludedTags") Collection<String> excludedTags);

    @Query("""
            SELECT new org.yearup.repository.projection.RecipeCandidate(
                r.recipeId, r.slug, r.name, r.localName, r.servings,
                r.prepMinutes + r.cookMinutes + r.restMinutes,
                r.difficulty, r.spiceLevel,
                c.countryId, c.isoCode, c.name, c.cuisineName)
            FROM Recipe r
            JOIN Country c ON c.countryId = r.countryId
            WHERE r.recipeId = :recipeId AND r.published = true
            """)
    Optional<RecipeCandidate> findPublishedCandidate(
            @Param("recipeId") int recipeId);

    // Every published recipe without these tags and ingredients
    @Query("""
            SELECT new org.yearup.repository.projection.RecipeCandidate(
                r.recipeId, r.slug, r.name, r.localName, r.servings,
                r.prepMinutes + r.cookMinutes + r.restMinutes,
                r.difficulty, r.spiceLevel,
                c.countryId, c.isoCode, c.name, c.cuisineName)
            FROM Recipe r
            JOIN Country c ON c.countryId = r.countryId
            WHERE r.published = true
              AND NOT EXISTS (
                   SELECT 1
                   FROM RecipeIngredient ri
                   JOIN IngredientTag t ON t.ingredientId = ri.ingredientId
                   WHERE ri.recipeId = r.recipeId AND t.tag IN :excludedTags)
              AND NOT EXISTS (
                   SELECT 1
                   FROM RecipeIngredient ri
                   WHERE ri.recipeId = r.recipeId
                     AND ri.ingredientId IN :excludedIngredientIds)
            ORDER BY r.recipeId
            """)
    List<RecipeCandidate> findPublishedWithout(
            @Param("excludedTags") Collection<String> excludedTags,
            @Param("excludedIngredientIds")
            Collection<Integer> excludedIngredientIds);

    @Query("""
            SELECT new org.yearup.repository.projection.RecipeText(
                r.recipeId, r.name, r.localName, r.description,
                c.name, c.cuisineName, r.difficulty, r.spiceLevel,
                r.prepMinutes + r.cookMinutes + r.restMinutes)
            FROM Recipe r
            JOIN Country c ON c.countryId = r.countryId
            WHERE r.published = true
            ORDER BY r.recipeId
            """)
    List<RecipeText> findPublishedTexts();
}
