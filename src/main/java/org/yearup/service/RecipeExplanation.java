package org.yearup.service;

import org.yearup.ai.PhraseChoice;
import org.yearup.models.CoverageStatus;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Every sentence that may describe a recommendation, filled in with verified
 * data. An AI model may choose between them, but cannot write its own.
 * The first choice of each kind is the default.
 */
record RecipeExplanation(
        Map<String, String> openings,
        Map<String, String> highlights,
        Map<String, String> closings,
        String stapleReminder)
{
    private static final int QUICK_MINUTES = 30;
    private static final int SPICY_LEVEL = 3;

    static RecipeExplanation of(RecipeEvaluation evaluation)
    {
        var recipe = evaluation.recipe();

        Map<String, String> openings = new LinkedHashMap<>();
        openings.put("TASTE", "Bring a taste of %s to your table with %s."
                .formatted(recipe.countryName(), recipe.name()));
        openings.put("NEXT_DISH", "%s could be your next dish."
                .formatted(recipe.name()));

        if (recipe.totalMinutes() <= QUICK_MINUTES)
        {
            openings.put("QUICK", "%s takes about %d minutes in total."
                    .formatted(recipe.name(), recipe.totalMinutes()));
        }

        if (recipe.spiceLevel() >= SPICY_LEVEL)
        {
            openings.put("SPICY", "%s is one for people who enjoy heat."
                    .formatted(recipe.name()));
        }

        Map<String, String> highlights = new LinkedHashMap<>();
        evaluation.required().stream()
                .filter(item -> item.coverageStatus() == CoverageStatus.IN_CART
                        || item.coverageStatus() == CoverageStatus.PARTIAL)
                .forEach(item -> highlights.put(
                        String.valueOf(item.row().ingredientId()),
                        "Your cart already includes one of its ingredients: %s."
                                .formatted(item.row().name())));

        int required = evaluation.requiredCount();
        int covered = evaluation.coveredCount();
        Map<String, String> closings = new LinkedHashMap<>();

        if (required == 0)
        {
            closings.put("NONE", "It needs no store ingredients.");
        }
        else if (covered == required)
        {
            closings.put("ALL", "All %d required store ingredients are covered."
                    .formatted(required));
        }
        else
        {
            closings.put("COVERED",
                    "%d of %d required store ingredients are covered."
                            .formatted(covered, required));
            closings.put("NEEDED",
                    "You still need %d of %d required store ingredients."
                            .formatted(required - covered, required));
        }

        List<String> staples = evaluation.ingredients().stream()
                .filter(item -> item.coverageStatus()
                        == CoverageStatus.UNCONFIRMED_STAPLE)
                .map(item -> item.row().name()).toList();

        return new RecipeExplanation(openings, highlights, closings,
                staples.isEmpty()
                        ? null
                        : "Check that you have: " + String.join(", ", staples)
                                + ".");
    }

    String defaultText()
    {
        return join(first(openings), first(highlights), first(closings));
    }

    PhraseChoice.Request toRequest()
    {
        return new PhraseChoice.Request(
                toOptions(openings), toOptions(highlights), toOptions(closings));
    }

    /**
     * Turns the model's choice into text. This check is what stops a model from
     * adding its own facts.
     *
     * @param selection the IDs that the model returned
     * @return the sentences; empty unless every ID is one that was offered
     */
    Optional<String> render(PhraseChoice.Selection selection)
    {
        String opening = openings.get(selection.openingId());
        String highlight = highlights.get(selection.highlightId());
        String closing = closings.get(selection.closingId());

        // Without highlights to offer, only a missing choice is valid.
        boolean highlightIsValid = highlights.isEmpty()
                ? selection.highlightId() == null
                : highlight != null;

        return opening == null || closing == null || !highlightIsValid
                ? Optional.empty()
                : Optional.of(join(opening, highlight, closing));
    }

    private String join(String... sentences)
    {
        return Stream.concat(
                        Arrays.stream(sentences),
                        Stream.ofNullable(stapleReminder))
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
    }

    private static List<PhraseChoice.Option> toOptions(
            Map<String, String> sentences)
    {
        return sentences.entrySet().stream()
                .map(entry -> new PhraseChoice.Option(
                        entry.getKey(), entry.getValue()))
                .toList();
    }

    private static String first(Map<String, String> sentences)
    {
        return sentences.values().stream().findFirst().orElse(null);
    }
}
