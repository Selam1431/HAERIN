package org.yearup.repository;

import org.yearup.repository.projection.RecipeLine;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.yearup.models.RecipeIngredient;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.util.List;

@Repository
public interface RecipeIngredientRepository
        extends JpaRepository<RecipeIngredient, Integer>
{
    @Query("""
            SELECT new org.yearup.repository.projection.RecipeIngredientRow(
                i.ingredientId, i.name, ri.displayQuantity, ri.displayUnit,
                ri.requiredQuantity, i.baseUnit, ri.preparation,
                ri.optional, i.staple)
            FROM RecipeIngredient ri
            JOIN Ingredient i ON i.ingredientId = ri.ingredientId
            WHERE ri.recipeId = :recipeId
            ORDER BY ri.sortOrder, ri.recipeIngredientId
            """)
    List<RecipeIngredientRow> findRowsByRecipeId(
            @Param("recipeId") int recipeId);

    // Callers must pass published recipes only.
    @Query("""
            SELECT new org.yearup.repository.projection.RecipeLine(
                ri.recipeId, i.ingredientId, i.name, ri.displayQuantity,
                ri.displayUnit, ri.requiredQuantity, i.baseUnit,
                ri.preparation, ri.optional, i.staple)
            FROM RecipeIngredient ri
            JOIN Ingredient i ON i.ingredientId = ri.ingredientId
            WHERE ri.recipeId IN :recipeIds
            ORDER BY ri.recipeId, ri.sortOrder, ri.recipeIngredientId
            """)
    List<RecipeLine> findLinesByRecipeIds(
            @Param("recipeIds") Collection<Integer> recipeIds);
}
