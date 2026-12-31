package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.ai.AiServiceClient;
import org.yearup.ai.AiUnavailableException;
import org.yearup.models.AiFallbackReason;
import org.yearup.models.ExplanationSource;
import org.yearup.models.dto.ExplanationDto;
import org.yearup.models.dto.RecipeSelectionDto;

import java.util.Optional;

/**
 * Explains one recommendation. An AI model may pick the sentences. If it
 * cannot, the default sentences are used, so this never fails because of AI.
 * Not transactional: a slow model must not hold a database connection.
 */
@Service
public class ExplanationService
{
    private final RecommendationService recommendationService;
    private final AiServiceClient aiServiceClient;

    public ExplanationService(
            RecommendationService recommendationService,
            AiServiceClient aiServiceClient)
    {
        this.recommendationService = recommendationService;
        this.aiServiceClient = aiServiceClient;
    }

    /**
     * Explains one recommendation in a few short sentences. The model only picks
     * the IDs of sentences that Java has already filled in with verified data. If
     * it picks an ID that was not offered, or does not answer, the default
     * sentences are used.
     *
     * @param userId    the customer
     * @param recipeId  the recipe
     * @param selection the servings and ingredient choices
     * @return the text, its source and the reason for a fallback
     * @throws org.springframework.web.server.ResponseStatusException 404 if the
     *         recipe is missing or unpublished, or 400 if the choices do not fit it
     */
    public ExplanationDto explain(
            int userId, int recipeId, RecipeSelectionDto selection)
    {
        RecipeExplanation explanation = RecipeExplanation.of(
                recommendationService.evaluate(userId, recipeId, selection));

        try
        {
            Optional<String> text = explanation.render(
                    aiServiceClient.choose(explanation.toRequest()));

            return text.isPresent()
                    ? new ExplanationDto(recipeId, text.get(),
                            ExplanationSource.AI_SELECTED, null)
                    : fallback(recipeId, explanation,
                            AiFallbackReason.INVALID_RESPONSE);
        }
        catch (AiUnavailableException e)
        {
            return fallback(recipeId, explanation, e.getReason());
        }
    }

    private ExplanationDto fallback(
            int recipeId, RecipeExplanation explanation, AiFallbackReason reason)
    {
        return new ExplanationDto(recipeId, explanation.defaultText(),
                ExplanationSource.TEMPLATE, reason);
    }
}
