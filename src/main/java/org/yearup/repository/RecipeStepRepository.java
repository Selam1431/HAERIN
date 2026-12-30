package org.yearup.repository;

import java.util.Collection;
import org.yearup.repository.projection.RecipeStage;
import org.yearup.models.dto.RecommendationDetailDto.CookingStageDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.yearup.models.RecipeStep;
import org.yearup.models.dto.RecipeStepDto;

import java.util.List;

@Repository
public interface RecipeStepRepository extends JpaRepository<RecipeStep, Integer>
{
    @Query("""
            SELECT new org.yearup.models.dto.RecipeStepDto(
                s.stepNumber, s.instruction, s.timerSeconds)
            FROM RecipeStep s
            WHERE s.recipeId = :recipeId
            ORDER BY s.stepNumber
            """)
    List<RecipeStepDto> findStepsByRecipeId(@Param("recipeId") int recipeId);

    @Query("""
            SELECT new org.yearup.models.dto.RecommendationDetailDto$CookingStageDto(
                s.recipeStepId, s.stepNumber, s.instruction, s.timerSeconds)
            FROM RecipeStep s
            WHERE s.recipeId = :recipeId
            ORDER BY s.stepNumber
            """)
    List<CookingStageDto> findStagesByRecipeId(@Param("recipeId") int recipeId);

    // Callers must pass published recipes only.
    @Query("""
            SELECT new org.yearup.repository.projection.RecipeStage(
                s.recipeId, s.recipeStepId, s.stepNumber, s.instruction,
                s.timerSeconds)
            FROM RecipeStep s
            WHERE s.recipeId IN :recipeIds
            ORDER BY s.recipeId, s.stepNumber
            """)
    List<RecipeStage> findStagesByRecipeIds(
            @Param("recipeIds") Collection<Integer> recipeIds);
}
