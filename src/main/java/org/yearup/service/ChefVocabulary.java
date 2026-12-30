package org.yearup.service;

import org.yearup.models.DietaryTag;
import org.yearup.models.dto.CountrySummaryDto;
import org.yearup.repository.projection.IngredientFact;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static java.util.Map.entry;
import static org.yearup.models.DietaryTag.*;

/**
 * The words the chef knows. Ingredients and countries come from the database,
 * so new rows work without a code change. The lists below only add everyday
 * words for things the database already knows. They never say that one
 * ingredient can replace another.
 */
final class ChefVocabulary
{
    // Longest phrase that is looked up, in words
    static final int MAX_WORDS = 4;

    // Wanted: any of these ingredients. Empty when no ingredient has the name.
    record Wanted(String word, Set<Integer> ingredientIds)
    {
    }

    // Unwanted: all of these. All sets are empty for a known food that no
    // recipe uses.
    record Unwanted(
            String word,
            Set<Integer> ingredientIds,
            Set<DietaryTag> tags,
            Set<Integer> countryIds)
    {
    }

    // countryIds is empty for a cuisine we do not offer.
    record Cuisine(String word, Set<Integer> countryIds)
    {
    }

    private static final Map<String, Set<DietaryTag>> TAG_WORDS = normalized(
            Map.ofEntries(
                    entry("meat", Set.of(MEAT)),
                    entry("red meat", Set.of(BEEF, PORK)),
                    entry("beef", Set.of(BEEF)),
                    entry("steak", Set.of(BEEF)),
                    entry("pork", Set.of(PORK)),
                    entry("bacon", Set.of(PORK)),
                    entry("ham", Set.of(PORK)),
                    entry("pig", Set.of(PORK)),
                    entry("chicken", Set.of(POULTRY)),
                    entry("poultry", Set.of(POULTRY)),
                    entry("turkey", Set.of(POULTRY)),
                    entry("duck", Set.of(POULTRY)),
                    entry("fish", Set.of(FISH)),
                    entry("salmon", Set.of(FISH)),
                    entry("tuna", Set.of(FISH)),
                    entry("cod", Set.of(FISH)),
                    entry("anchovy", Set.of(FISH)),
                    entry("seafood", Set.of(FISH, SHELLFISH)),
                    entry("shellfish", Set.of(SHELLFISH)),
                    entry("shrimp", Set.of(SHELLFISH)),
                    entry("prawn", Set.of(SHELLFISH)),
                    entry("crab", Set.of(SHELLFISH)),
                    entry("lobster", Set.of(SHELLFISH)),
                    entry("clam", Set.of(SHELLFISH)),
                    entry("mussel", Set.of(SHELLFISH)),
                    entry("oyster", Set.of(SHELLFISH)),
                    entry("scallop", Set.of(SHELLFISH)),
                    entry("squid", Set.of(SHELLFISH)),
                    entry("dairy", Set.of(DAIRY)),
                    entry("milk", Set.of(DAIRY)),
                    entry("lactose", Set.of(DAIRY)),
                    entry("cheese", Set.of(DAIRY)),
                    entry("cream", Set.of(DAIRY)),
                    entry("yogurt", Set.of(DAIRY)),
                    entry("egg", Set.of(EGG)),
                    entry("gluten", Set.of(GLUTEN)),
                    entry("wheat", Set.of(GLUTEN)),
                    entry("soy", Set.of(SOY)),
                    entry("soya", Set.of(SOY)),
                    entry("peanut", Set.of(PEANUT)),
                    entry("nut", Set.of(PEANUT, TREE_NUT)),
                    entry("tree nut", Set.of(TREE_NUT)),
                    entry("almond", Set.of(TREE_NUT)),
                    entry("cashew", Set.of(TREE_NUT)),
                    entry("walnut", Set.of(TREE_NUT)),
                    entry("pecan", Set.of(TREE_NUT)),
                    entry("pistachio", Set.of(TREE_NUT)),
                    entry("hazelnut", Set.of(TREE_NUT)),
                    entry("sesame", Set.of(SESAME)),
                    entry("alcohol", Set.of(ALCOHOL)),
                    entry("wine", Set.of(ALCOHOL)),
                    entry("animal rennet", Set.of(ANIMAL_RENNET)),
                    entry("rennet", Set.of(ANIMAL_RENNET))));

    // Tag words that also work as a wish. "Chicken" is not here, because the
    // POULTRY tag includes chicken broth.
    private static final Set<String> WANTED_TAG_WORDS =
            Set.of("meat", "beef", "pork", "nut");

    // Other names for the same ingredient, and words for a kind of ingredient
    private static final Map<String, List<String>> OTHER_NAMES = normalized(
            Map.ofEntries(
                    entry("chicken", List.of("Chicken thigh")),
                    entry("green onion", List.of("Scallion")),
                    entry("spring onion", List.of("Scallion")),
                    entry("onion", List.of("Red onion", "Scallion")),
                    entry("coriander", List.of("Cilantro")),
                    entry("minced beef", List.of("Ground beef")),
                    entry("minced pork", List.of("Ground pork")),
                    entry("chinese cabbage", List.of("Napa cabbage")),
                    entry("chili", List.of("Dried red chile")),
                    entry("chilli", List.of("Dried red chile")),
                    entry("chilies", List.of("Dried red chile")),
                    entry("tteok", List.of("Korean rice cake")),
                    entry("pasta", List.of("Spaghetti")),
                    entry("noodle", List.of("Ramen noodle", "Spaghetti")),
                    entry("cheese", List.of("Mozzarella", "Pecorino Romano")),
                    entry("pecorino", List.of("Pecorino Romano")),
                    entry("corn starch", List.of("Cornstarch"))));

    // Too general to stand for the ingredient whose name ends with them:
    // a "chocolate cake" is not a Korean rice cake.
    private static final Set<String> GENERAL_WORDS = Set.of("cake", "sauce",
            "wrapper", "blend", "romano", "oil", "pepper", "broth");

    // Foods customers may name although no recipe uses them. The database is
    // always asked first.
    private static final Set<String> OTHER_FOODS = normalized(Set.of(
            "tofu", "salmon", "tuna", "shrimp", "prawn", "fish", "seafood",
            "shellfish", "crab", "lobster", "squid", "lamb", "goat", "turkey",
            "duck", "bacon", "ham", "sausage", "steak", "mushroom", "potato",
            "sweet potato", "broccoli", "cauliflower", "zucchini", "eggplant",
            "bell pepper", "cucumber", "lettuce", "kale", "celery", "corn",
            "pea", "chickpea", "pumpkin", "olive", "lemon", "apple", "orange",
            "pineapple", "mango", "coconut", "coconut milk", "milk", "cream",
            "yogurt", "honey", "chocolate", "oat", "quinoa", "bread",
            "almond", "cashew", "walnut", "mint", "parsley", "kimchi"));

    private static final Map<String, Set<String>> COUNTRY_WORDS = normalized(
            Map.of(
                    "korea", Set.of("KR"),
                    "south korean", Set.of("KR"),
                    "asian", Set.of("KR", "CN", "JP", "TH", "VN", "IN"),
                    "asia", Set.of("KR", "CN", "JP", "TH", "VN", "IN"),
                    "african", Set.of("ET", "MA", "NG", "EG"),
                    "africa", Set.of("ET", "MA", "NG", "EG"),
                    "european", Set.of("IT", "FR", "ES", "GR", "DE"),
                    "europe", Set.of("IT", "FR", "ES", "GR", "DE")));

    private static final Set<String> OTHER_CUISINES = normalized(Set.of(
            "thai", "thailand", "indian", "india", "french", "france",
            "vietnamese", "vietnam", "greek", "greece", "spanish", "spain",
            "turkish", "lebanese", "lebanon", "moroccan", "morocco",
            "american", "german", "germany", "british", "english", "irish",
            "caribbean", "jamaican", "jamaica", "cuban", "brazilian",
            "brazil", "peruvian", "peru", "argentinian", "colombian",
            "nigerian", "nigeria", "egyptian", "persian", "iranian",
            "pakistani", "indonesian", "malaysian", "filipino", "taiwanese",
            "polish", "russian", "ukrainian", "portuguese", "swedish",
            "cajun", "mediterranean", "middle eastern", "latin",
            "latin american", "hawaiian", "nepali"));

    private final Map<String, Set<Integer>> idsByName = new HashMap<>();
    private final Map<Integer, String> names = new TreeMap<>();
    private final Map<Integer, Set<DietaryTag>> tags = new HashMap<>();
    private final Set<Integer> staples = new HashSet<>();
    private final Map<Integer, CountrySummaryDto> countries = new TreeMap<>();

    ChefVocabulary(
            List<IngredientFact> ingredients,
            List<CountrySummaryDto> countries)
    {
        for (IngredientFact fact : ingredients)
        {
            names.put(fact.ingredientId(), fact.name());
            idsByName.put(normalize(fact.name()), Set.of(fact.ingredientId()));
            Set<DietaryTag> own = tags.computeIfAbsent(fact.ingredientId(),
                    id -> EnumSet.noneOf(DietaryTag.class));

            if (fact.tag() != null)
            {
                own.add(DietaryTag.valueOf(fact.tag()));
            }

            if (fact.staple())
            {
                staples.add(fact.ingredientId());
            }
        }

        countries.forEach(country ->
                this.countries.put(country.countryId(), country));
    }

    // ==========================================
    // LOOKUPS (phrases must be normalized)
    // ==========================================

    Optional<Wanted> wanted(String phrase)
    {
        Set<Integer> ids = new TreeSet<>(
                idsByName.getOrDefault(phrase, Set.of()));
        ids.addAll(idsOf(OTHER_NAMES.getOrDefault(phrase, List.of())));

        if (ids.isEmpty() && WANTED_TAG_WORDS.contains(phrase))
        {
            TAG_WORDS.get(phrase).forEach(tag -> ids.addAll(idsWithTag(tag)));
        }

        // "Rice" finds "Jasmine rice", but not "Rice vinegar".
        if (ids.isEmpty() && !GENERAL_WORDS.contains(phrase))
        {
            idsByName.forEach((name, own) ->
            {
                if (name.endsWith(" " + phrase))
                {
                    ids.addAll(own);
                }
            });
        }

        // Staples are not sold here, so they say nothing about a recipe.
        ids.removeAll(staples);

        return ids.isEmpty() && !OTHER_FOODS.contains(phrase)
                ? Optional.empty()
                : Optional.of(new Wanted(phrase, ids));
    }

    // Hides more rather than less: "rice" also covers rice cakes and vinegar.
    Optional<Unwanted> unwanted(String phrase)
    {
        Optional<Cuisine> cuisine = cuisine(phrase);

        // Before the ingredients: "not Korean" is not about Korean rice cakes.
        if (cuisine.isPresent())
        {
            return Optional.of(new Unwanted(phrase, Set.of(), Set.of(),
                    cuisine.get().countryIds()));
        }

        Set<DietaryTag> hidden = TAG_WORDS.getOrDefault(phrase, Set.of());
        Set<Integer> ids = new TreeSet<>(
                idsOf(OTHER_NAMES.getOrDefault(phrase, List.of())));
        idsByName.forEach((name, own) ->
        {
            if ((" " + name + " ").contains(" " + phrase + " "))
            {
                ids.addAll(own);
            }
        });

        // The tag already covers these.
        ids.removeIf(id -> !Collections.disjoint(tags.get(id), hidden));

        return ids.isEmpty() && hidden.isEmpty()
                && !OTHER_FOODS.contains(phrase)
                ? Optional.empty()
                : Optional.of(new Unwanted(phrase, ids, hidden, Set.of()));
    }

    Optional<Cuisine> cuisine(String phrase)
    {
        Set<String> codes = COUNTRY_WORDS.getOrDefault(phrase, Set.of());
        Set<Integer> ids = countries.values().stream()
                .filter(country -> codes.contains(country.isoCode())
                        || normalize(country.name()).equals(phrase)
                        || normalize(country.cuisineName()).equals(phrase))
                .map(CountrySummaryDto::countryId)
                .collect(Collectors.toCollection(TreeSet::new));

        return ids.isEmpty() && !OTHER_CUISINES.contains(phrase)
                ? Optional.empty()
                : Optional.of(new Cuisine(phrase, ids));
    }

    // ==========================================
    // FACTS
    // ==========================================

    String ingredientName(int ingredientId)
    {
        return names.get(ingredientId);
    }

    Set<DietaryTag> tagsOf(int ingredientId)
    {
        return tags.getOrDefault(ingredientId, Set.of());
    }

    Collection<CountrySummaryDto> countries()
    {
        return countries.values();
    }

    String cuisineName(int countryId)
    {
        return countries.get(countryId).cuisineName();
    }

    Set<Integer> unknownIngredients(Collection<Integer> ids)
    {
        return ids.stream().filter(id -> !names.containsKey(id))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    Set<Integer> unknownCountries(Collection<Integer> ids)
    {
        return ids.stream().filter(id -> !countries.containsKey(id))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private Set<Integer> idsOf(List<String> ingredientNames)
    {
        return ingredientNames.stream()
                .flatMap(name -> idsByName.getOrDefault(
                        normalize(name), Set.of()).stream())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private Set<Integer> idsWithTag(DietaryTag tag)
    {
        return tags.entrySet().stream()
                .filter(item -> item.getValue().contains(tag))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    // ==========================================
    // WORD FORMS
    // ==========================================

    // Lowercase words in the singular, separated by single spaces
    static String normalize(String text)
    {
        return Stream.of(text.toLowerCase(Locale.ROOT)
                        .split("[^\\p{L}\\p{M}\\p{N}]+"))
                .filter(word -> !word.isEmpty())
                .map(ChefVocabulary::singular)
                .collect(Collectors.joining(" "));
    }

    // Simple English rules. Both sides of a comparison use them, so an odd
    // result for an unusual word does no harm.
    static String singular(String word)
    {
        if (word.length() > 4 && word.endsWith("ies"))
        {
            return word.substring(0, word.length() - 3) + "y";
        }

        if (word.length() > 4 && word.matches(".*(oes|shes|ches|sses|xes)"))
        {
            return word.substring(0, word.length() - 2);
        }

        return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")
                ? word.substring(0, word.length() - 1)
                : word;
    }

    private static <T> Map<String, T> normalized(Map<String, T> words)
    {
        return words.entrySet().stream().collect(Collectors.toMap(
                item -> normalize(item.getKey()), Map.Entry::getValue,
                (first, second) -> first));
    }

    private static Set<String> normalized(Set<String> words)
    {
        return words.stream().map(ChefVocabulary::normalize)
                .collect(Collectors.toSet());
    }
}
