package org.yearup.repository.projection;

// One ingredient and one of its tags. tag is null when it has none.
public record IngredientFact(
        int ingredientId, String name, boolean staple, String tag)
{
}
