package org.yearup.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The customer's choices for one recipe. atHomeIds are ingredients the
 * customer says they already have. Sets make duplicate IDs harmless.
 */
record IngredientSelection(
        Set<Integer> atHomeIds,
        Set<Integer> optionalIds,
        Set<Integer> stapleIds)
{
    static IngredientSelection of(
            Collection<Integer> atHomeIds,
            Collection<Integer> optionalIds,
            Collection<Integer> stapleIds)
    {
        return new IngredientSelection(
                toSet(atHomeIds), toSet(optionalIds), toSet(stapleIds));
    }

    // atHomeWord names the first list the way the request does.
    void validate(List<RecipeIngredientRow> rows, String atHomeWord)
    {
        Set<Integer> includedIds = new TreeSet<>(optionalIds);
        includedIds.addAll(stapleIds);

        Set<Integer> allIds = new TreeSet<>(atHomeIds);
        allIds.addAll(includedIds);

        rejectIfAny(without(allIds, rows, row -> true),
                "Ingredients not in this recipe: ");

        Set<Integer> contradictory = new TreeSet<>(atHomeIds);
        contradictory.retainAll(includedIds);
        rejectIfAny(contradictory, "Ingredients cannot be both "
                + atHomeWord + " and included: ");

        rejectIfAny(without(optionalIds, rows, RecipeIngredientRow::optional),
                "Ingredients that are not optional: ");
        rejectIfAny(without(stapleIds, rows, RecipeIngredientRow::staple),
                "Ingredients that are not staples: ");
    }

    // The IDs that no matching recipe row has
    private static Set<Integer> without(
            Set<Integer> ids,
            List<RecipeIngredientRow> rows,
            Predicate<RecipeIngredientRow> condition)
    {
        Set<Integer> remaining = new TreeSet<>(ids);
        rows.stream().filter(condition)
                .map(RecipeIngredientRow::ingredientId)
                .forEach(remaining::remove);

        return remaining;
    }

    private static void rejectIfAny(Set<Integer> ids, String message)
    {
        if (!ids.isEmpty())
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    message + ids.stream()
                            .map(String::valueOf)
                            .collect(Collectors.joining(", "))
            );
        }
    }

    private static Set<Integer> toSet(Collection<Integer> ids)
    {
        return ids == null ? Set.of() : Set.copyOf(ids);
    }
}
