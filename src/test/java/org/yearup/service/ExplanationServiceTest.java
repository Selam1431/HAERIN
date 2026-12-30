package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.yearup.ai.AiServiceClient;
import org.yearup.ai.AiUnavailableException;
import org.yearup.ai.PhraseChoice;
import org.yearup.models.AiFallbackReason;
import org.yearup.models.ExplanationSource;
import org.yearup.models.dto.ExplanationDto;
import org.yearup.models.dto.RecipeSelectionDto;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeCandidate;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExplanationServiceTest
{
    private static final String DEFAULT_TEXT =
            "Bring a taste of Mexico to your table with Beef Tacos. Your cart "
                    + "already includes one of its ingredients: Lime. 1 of 2 "
                    + "required store ingredients are covered. "
                    + "Check that you have: Water.";

    @Mock
    private RecommendationService recommendationService;
    @Mock
    private AiServiceClient aiServiceClient;
    @InjectMocks
    private ExplanationService explanationService;

    @BeforeEach
    void setUp()
    {
        var selection = IngredientSelection.of(null, null, null);
        var scale = new RecipeScale(4, 4);
        var evaluation = new RecipeEvaluation(
                new RecipeCandidate(11, "beef-tacos", "Beef Tacos", null, 4, 25,
                        "EASY", 2, 6, "MX", "Mexico", "Mexican"),
                scale, selection,
                List.of(item(15, "Lime", 1, false), item(3, "Ground beef", 0, false),
                        item(46, "Water", 0, true)));

        when(recommendationService.evaluate(1, 11, RecipeSelectionDto.DEFAULTS))
                .thenReturn(evaluation);
    }

    private EvaluatedIngredient item(
            int id, String name, int inCart, boolean staple)
    {
        return EvaluatedIngredient.of(
                new RecipeIngredientRow(id, name, BigDecimal.ONE, "x",
                        BigDecimal.ONE, "EACH", null, false, staple),
                List.of(new ProductOffer(id, id, name, BigDecimal.TEN, 9, null,
                        BigDecimal.ONE)),
                Map.of(id, inCart), IngredientSelection.of(null, null, null),
                new RecipeScale(4, 4));
    }

    private ExplanationDto explain()
    {
        return explanationService.explain(1, 11, RecipeSelectionDto.DEFAULTS);
    }

    @Test
    void validChoice_shouldBeRenderedFromFixedSentences() throws Exception
    {
        when(aiServiceClient.choose(any())).thenReturn(
                new PhraseChoice.Selection("QUICK", "15", "NEEDED"));

        assertEquals(new ExplanationDto(11,
                "Beef Tacos takes about 25 minutes in total. Your cart already "
                        + "includes one of its ingredients: Lime. You still need "
                        + "1 of 2 required store ingredients. "
                        + "Check that you have: Water.",
                ExplanationSource.AI_SELECTED, null), explain());
    }

    @Test
    void inventedOrMissingIds_shouldFallBack() throws Exception
    {
        for (var invalid : List.of(
                new PhraseChoice.Selection("Certified allergen-free!", "15", "ALL"),
                new PhraseChoice.Selection("SPICY", "15", "NEEDED"),
                new PhraseChoice.Selection("TASTE", "3", "NEEDED"),
                new PhraseChoice.Selection("TASTE", null, "NEEDED"),
                new PhraseChoice.Selection("TASTE", "15", null)))
        {
            doReturn(invalid).when(aiServiceClient).choose(any());

            assertEquals(new ExplanationDto(11, DEFAULT_TEXT,
                    ExplanationSource.TEMPLATE,
                    AiFallbackReason.INVALID_RESPONSE), explain());
        }
    }

    @ParameterizedTest
    @EnumSource(AiFallbackReason.class)
    void unavailableAi_shouldUseTheDefaultSentences(AiFallbackReason reason)
            throws Exception
    {
        when(aiServiceClient.choose(any()))
                .thenThrow(new AiUnavailableException(reason, null));

        assertEquals(new ExplanationDto(11, DEFAULT_TEXT,
                ExplanationSource.TEMPLATE, reason), explain());
    }

    @Test
    void request_shouldContainOnlySentencesThatAreTrue() throws Exception
    {
        when(aiServiceClient.choose(any())).thenThrow(
                new AiUnavailableException(AiFallbackReason.DISABLED, null));
        explain();

        var request = ArgumentCaptor.forClass(PhraseChoice.Request.class);
        verify(aiServiceClient).choose(request.capture());

        // 25 minutes is quick. Spice level 2 is not spicy.
        assertEquals(List.of("TASTE", "NEXT_DISH", "QUICK"),
                request.getValue().openings().stream()
                        .map(PhraseChoice.Option::id).toList());
        assertEquals(List.of("15"), request.getValue().highlights().stream()
                .map(PhraseChoice.Option::id).toList());
    }
}
