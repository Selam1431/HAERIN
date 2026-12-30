package org.yearup.models;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;

import java.util.Arrays;
import java.util.Optional;

// The only sort options clients may use. Client text never reaches the query.
public enum RecipeSort
{
    NAME("name", "r.name"),
    TOTAL_MINUTES("totalMinutes",
            "(r.prepMinutes + r.cookMinutes + r.restMinutes)"),
    SPICE_LEVEL("spiceLevel", "r.spiceLevel");

    private final String parameter;
    private final String expression;

    RecipeSort(String parameter, String expression)
    {
        this.parameter = parameter;
        this.expression = expression;
    }

    public static Optional<RecipeSort> fromParameter(String parameter)
    {
        return Arrays.stream(values())
                .filter(sort -> sort.parameter.equals(parameter))
                .findFirst();
    }

    public Sort toSort(Sort.Direction direction)
    {
        // JpaSort.unsafe is needed for the sum. It is safe here because the
        // expression is a constant. The unique ID keeps pages deterministic.
        return JpaSort.unsafe(direction, expression)
                .and(JpaSort.unsafe(Sort.Direction.ASC, "r.recipeId"));
    }
}
