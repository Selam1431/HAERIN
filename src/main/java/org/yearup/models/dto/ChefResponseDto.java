package org.yearup.models.dto;

import org.yearup.models.AiFallbackReason;
import org.yearup.models.ChefConstraint;
import org.yearup.models.ChefOutcome;
import org.yearup.models.ClarificationReason;
import org.yearup.models.CostBasis;
import org.yearup.models.SearchMode;
import org.yearup.models.dto.RecommendationDetailDto.CookingStageDto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Structured on purpose: a client shows dishes, not a chat. Send criteria back
 * to refine the search. All texts are fixed wording, never written by a model.
 */
public record ChefResponseDto(
        ChefOutcome outcome,
        ChefCriteriaDto criteria,
        List<Understood> understood,
        List<Clarification> clarifications,
        // All matching recipes, before the limit was applied
        int totalMatches,
        List<Result> results,
        List<Relaxation> relaxations,
        List<IngredientReference> suggestedConfirmations,
        Search search,
        List<String> notices
)
{
    public record Understood(ChefConstraint constraint, String label)
    {
    }

    // term is the part of the message that caused the question, or null.
    public record Clarification(
            ClarificationReason reason,
            String term,
            String message,
            List<Option> options
    )
    {
    }

    // Send criteria without a message to choose this answer.
    public record Option(String label, ChefCriteriaDto criteria)
    {
    }

    // One change that would give results. Diets and exclusions are never
    // suggested here.
    public record Relaxation(
            ChefConstraint constraint,
            String label,
            int matches,
            ChefCriteriaDto criteria
    )
    {
    }

    public record IngredientReference(int ingredientId, String name)
    {
    }

    public record Search(SearchMode mode, AiFallbackReason fallbackReason)
    {
    }

    public record Result(
            // Compared with the real cart and the confirmed ingredients
            RecipeRecommendationDto recommendation,
            Costs costs,
            List<Integer> matchedIngredientIds,
            // Null when there was no text to search for
            Boolean matchesSearchWords,
            List<CookingStageDto> stages
    )
    {
    }

    public record Costs(
            Cost fullRecipe,
            Cost withCart,
            Cost withConfirmed,
            Cost withCartAndConfirmed,
            // The one that a budget is compared with
            CostBasis budgetBasis
    )
    {
    }

    // complete is false when something required cannot be bought, so that the
    // real cost is higher or unknown.
    public record Cost(BigDecimal amount, boolean complete)
    {
    }
}
