package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.yearup.ai.RecipeSearchClient.Document;
import org.yearup.repository.projection.RecipeText;
import org.yearup.service.RecipeTextSearch.Entry;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecipeTextSearchTest
{
    private static final Entry RAMEN = Entry.of(new RecipeText(7,
                    "Shoyu Ramen", "醤油ラーメン", "Springy noodles in a broth.",
                    "Japan", "Japanese", "MEDIUM", 0, 40),
            List.of("Ramen noodle", "Egg"), List.of("EGG", "GLUTEN"));
    private static final Entry TACOS = Entry.of(new RecipeText(11,
                    "Beef Tacos", null, "Warm tortillas with egg.",
                    "Mexico", "Mexican", "EASY", 2, 25),
            List.of("Ground beef"), List.of("BEEF", "MEAT"));

    @Test
    void document_shouldContainEveryFactOnce()
    {
        assertEquals("Shoyu Ramen (醤油ラーメン). Japanese dish from Japan. "
                + "Springy noodles in a broth. Ingredients: Ramen noodle, Egg. "
                + "Difficulty: medium. Spice level 0 of 5. 40 minutes. "
                + "Contains: EGG, GLUTEN.", RAMEN.document());
    }

    @Test
    void keywords_shouldPreferNamesAndIngredients()
    {
        var entries = List.of(RAMEN, TACOS);
        var egg = RecipeTextSearch.keywordScores("eggs", entries);
        assertTrue(egg.get(7) > egg.get(11));

        assertEquals(java.util.Set.of(7), RecipeTextSearch
                .keywordScores("ラーメン 醤油ラーメン", entries).keySet());
        // "A", "with" and "in" are in the texts, but they mean nothing.
        assertEquals(Map.of(), RecipeTextSearch
                .keywordScores("a birthday dish with candles in it", entries));
    }

    @Test
    void combine_shouldDropWeakMatchesWithoutAKeyword()
    {
        // 1: similar, 2: too different, 3: too different but has the word
        var scores = RecipeTextSearch.combine(
                Map.of(1, 0.50, 2, 0.499, 3, 0.40), Map.of(3, 2.0));

        assertEquals(java.util.Set.of(1, 3), scores.keySet());
        assertEquals(0.50, scores.get(1), 1e-9);
        assertEquals(0.45, scores.get(3), 1e-9);
    }

    @Test
    void version_shouldChangeWithEveryEdit()
    {
        String version = RecipeTextSearch.version(List.of(new Document(1, "a")));

        assertTrue(version.matches("[0-9a-f]{64}"));
        assertEquals(version,
                RecipeTextSearch.version(List.of(new Document(1, "a"))));
        assertNotEquals(version,
                RecipeTextSearch.version(List.of(new Document(1, "b"))));
        assertNotEquals(version,
                RecipeTextSearch.version(List.of(new Document(2, "a"))));
        assertNotEquals(version, RecipeTextSearch.version(List.of()));
    }
}
