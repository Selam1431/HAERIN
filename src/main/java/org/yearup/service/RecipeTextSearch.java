package org.yearup.service;

import org.springframework.stereotype.Component;
import org.yearup.ai.AiUnavailableException;
import org.yearup.ai.RecipeSearchClient;
import org.yearup.ai.RecipeSearchClient.Document;
import org.yearup.models.AiFallbackReason;
import org.yearup.models.SearchMode;
import org.yearup.repository.IngredientRepository;
import org.yearup.repository.RecipeIngredientRepository;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.projection.IngredientFact;
import org.yearup.repository.projection.RecipeLine;
import org.yearup.repository.projection.RecipeText;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Finds recipes for a free text by keywords and, when the AI service is
 * available, by meaning. It only ranks. Which recipes may be shown is decided
 * afterwards from MySQL, so an old search index cannot bring back a recipe.
 */
@Component
class RecipeTextSearch
{
    /**
     * scores holds the recipes that fit the text, higher is better.
     * wordMatches are those that contain at least one of its words.
     */
    record Relevance(
            SearchMode mode,
            AiFallbackReason fallbackReason,
            Map<Integer, Double> scores,
            Set<Integer> wordMatches)
    {
        static final Relevance NONE = new Relevance(
                SearchMode.NOT_NEEDED, null, Map.of(), Set.of());

        boolean isActive()
        {
            return mode != SearchMode.NOT_NEEDED;
        }
    }

    // Both values were measured with test queries. See docs/CHEF.md.
    static final double MIN_SIMILARITY = 0.50;
    static final double KEYWORD_WEIGHT = 0.05;

    private static final int NAME_WEIGHT = 3;
    private static final int FACT_WEIGHT = 2;

    private final RecipeRepository recipeRepository;
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final IngredientRepository ingredientRepository;
    private final RecipeSearchClient recipeSearchClient;

    RecipeTextSearch(
            RecipeRepository recipeRepository,
            RecipeIngredientRepository recipeIngredientRepository,
            IngredientRepository ingredientRepository,
            RecipeSearchClient recipeSearchClient)
    {
        this.recipeRepository = recipeRepository;
        this.recipeIngredientRepository = recipeIngredientRepository;
        this.ingredientRepository = ingredientRepository;
        this.recipeSearchClient = recipeSearchClient;
    }

    /**
     * Scores the published recipes for a text. If the AI service is slow, busy or
     * switched off, the keyword scores are used alone, so search keeps working.
     *
     * @param text the words that no filter used, or {@code null}
     * @return the scores, and whether AI helped or why it did not
     */
    // No transaction: a database connection must not wait for the AI service.
    Relevance search(String text)
    {
        if (text == null)
        {
            return Relevance.NONE;
        }

        List<Entry> entries = readEntries();

        if (entries.isEmpty())
        {
            return new Relevance(SearchMode.KEYWORDS, null, Map.of(), Set.of());
        }

        Map<Integer, Double> keywords = keywordScores(text, entries);

        try
        {
            List<Document> documents = entries.stream()
                    .map(entry -> new Document(
                            entry.recipe().recipeId(), entry.document()))
                    .toList();
            Map<Integer, Double> similarity = recipeSearchClient.search(
                    text, version(documents), documents);

            return new Relevance(SearchMode.HYBRID, null,
                    combine(similarity, keywords), keywords.keySet());
        }
        catch (AiUnavailableException e)
        {
            return new Relevance(SearchMode.KEYWORDS, e.getReason(),
                    keywords, keywords.keySet());
        }
    }

    static Map<Integer, Double> combine(
            Map<Integer, Double> similarity, Map<Integer, Double> keywords)
    {
        double best = keywords.values().stream()
                .mapToDouble(Double::doubleValue).max().orElse(1);
        Map<Integer, Double> scores = new HashMap<>();

        similarity.forEach((recipeId, score) ->
        {
            double keyword = keywords.getOrDefault(recipeId, 0.0) / best;

            if (score >= MIN_SIMILARITY || keyword > 0)
            {
                scores.put(recipeId, score + KEYWORD_WEIGHT * keyword);
            }
        });

        return scores;
    }

    // ==========================================
    // KEYWORDS
    // ==========================================

    // Rare words count more, and so do the name and the ingredients.
    static Map<Integer, Double> keywordScores(String text, List<Entry> entries)
    {
        Set<String> wanted = wordsOf(text);
        wanted.removeIf(ChefMessageParser::isFiller);
        Map<Integer, Double> scores = new HashMap<>();

        for (String word : wanted)
        {
            long recipesWithWord = entries.stream()
                    .filter(entry -> entry.weightOf(word) > 0).count();

            for (Entry entry : entries)
            {
                int weight = entry.weightOf(word);

                if (weight > 0)
                {
                    scores.merge(entry.recipe().recipeId(), weight * Math.log(
                                    1 + (double) entries.size() / recipesWithWord),
                            Double::sum);
                }
            }
        }

        return scores;
    }

    record Entry(
            RecipeText recipe,
            Set<String> nameWords,
            Set<String> factWords,
            Set<String> descriptionWords,
            String document)
    {
        static Entry of(RecipeText recipe, List<String> ingredients,
                        Collection<String> tags)
        {
            String localName = recipe.localName() == null
                    ? recipe.name()
                    : recipe.localName();

            // Also change the evaluation in docs/CHEF.md with this text.
            String document = "%s (%s). %s dish from %s. %s Ingredients: %s. "
                    .formatted(recipe.name(), localName, recipe.cuisineName(),
                            recipe.countryName(), recipe.description(),
                            String.join(", ", ingredients))
                    + "Difficulty: %s. Spice level %d of 5. %d minutes. Contains: %s."
                    .formatted(recipe.difficulty().toLowerCase(Locale.ROOT),
                            recipe.spiceLevel(), recipe.totalMinutes(),
                            String.join(", ", tags));

            return new Entry(recipe,
                    wordsOf(recipe.name() + " " + localName),
                    wordsOf(recipe.cuisineName() + " " + recipe.countryName()
                            + " " + String.join(" ", ingredients)),
                    wordsOf(recipe.description()),
                    document);
        }

        int weightOf(String word)
        {
            return (nameWords.contains(word) ? NAME_WEIGHT : 0)
                    + (factWords.contains(word) ? FACT_WEIGHT : 0)
                    + (descriptionWords.contains(word) ? 1 : 0);
        }
    }

    private static Set<String> wordsOf(String text)
    {
        return new TreeSet<>(List.of(
                ChefVocabulary.normalize(text).split(" ")));
    }

    // ==========================================
    // DOCUMENTS
    // ==========================================

    private List<Entry> readEntries()
    {
        List<RecipeText> recipes = recipeRepository.findPublishedTexts();

        if (recipes.isEmpty())
        {
            return List.of();
        }

        Map<Integer, Set<String>> tags = ingredientRepository.findFacts()
                .stream()
                .filter(fact -> fact.tag() != null)
                .collect(Collectors.groupingBy(IngredientFact::ingredientId,
                        Collectors.mapping(IngredientFact::tag,
                                Collectors.toCollection(TreeSet::new))));
        Map<Integer, List<RecipeLine>> lines = recipeIngredientRepository
                .findLinesByRecipeIds(recipes.stream()
                        .map(RecipeText::recipeId).toList())
                .stream().collect(Collectors.groupingBy(RecipeLine::recipeId));

        return recipes.stream().map(recipe ->
        {
            List<RecipeLine> own = lines.getOrDefault(
                    recipe.recipeId(), List.of());

            return Entry.of(recipe,
                    own.stream().filter(line -> !line.ingredient().staple())
                            .map(line -> line.ingredient().name()).toList(),
                    own.stream().flatMap(line -> tags.getOrDefault(
                                    line.ingredient().ingredientId(),
                                    Set.of()).stream())
                            .collect(Collectors.toCollection(TreeSet::new)));
        }).toList();
    }

    // Changes whenever a recipe is added, removed, hidden or edited
    static String version(List<Document> documents)
    {
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            for (Document document : documents)
            {
                digest.update((document.recipeId() + "|" + document.text()
                        + "\n").getBytes(StandardCharsets.UTF_8));
            }

            return HexFormat.of().formatHex(digest.digest());
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
