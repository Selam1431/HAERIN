package org.yearup.service;

import org.yearup.models.ClarificationReason;
import org.yearup.models.DietaryTag;
import org.yearup.models.Diet;
import org.yearup.models.Difficulty;
import org.yearup.models.dto.ChefCriteriaDto;
import org.yearup.models.dto.ChefResponseDto.Clarification;
import org.yearup.models.dto.ChefResponseDto.Option;
import org.yearup.service.ChefVocabulary.Cuisine;
import org.yearup.service.ChefVocabulary.Unwanted;
import org.yearup.service.ChefVocabulary.Wanted;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a message into exact filters with fixed rules. No AI is involved, so
 * the same message always gives the same result, and text in a message can
 * never act as an instruction.
 *
 * Every rule removes the words it understood. Restrictions come first. If a
 * word such as "no" or "allergic" is left at the end, the customer is asked,
 * because a restriction must never be ignored silently.
 */
final class ChefMessageParser
{
    record Parsed(
            ChefCriteriaDto criteria,
            List<Clarification> clarifications,
            // Named foods that no recipe uses
            Set<String> unusedFoods,
            // Those of them that the customer wants
            Set<String> wantedUnusedFoods,
            // Ingredients the customer seems to have at home
            Set<Integer> possiblyAtHome,
            boolean allergyMentioned,
            // False for a message such as "hello"
            boolean understood)
    {
    }

    // ==========================================
    // PATTERNS
    // ==========================================

    // Marks removed words, so that the words around them do not join up
    private static final String GAP = " § ";

    private static final Map<String, Integer> NUMBER_WORDS = Map.ofEntries(
            Map.entry("one", 1), Map.entry("two", 2), Map.entry("three", 3),
            Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6),
            Map.entry("seven", 7), Map.entry("eight", 8), Map.entry("nine", 9),
            Map.entry("ten", 10), Map.entry("twelve", 12),
            Map.entry("fifteen", 15), Map.entry("twenty", 20),
            Map.entry("thirty", 30), Map.entry("forty", 40),
            Map.entry("fifty", 50), Map.entry("sixty", 60));

    // Not part of a longer number, a range or a word
    private static final String NUM = "(?<![\\w.,$-])(?:\\d{1,6}(?:,\\d{3})*"
            + "(?:\\.\\d{1,2})?(?![\\d.,]*\\d)|(?:"
            + String.join("|", NUMBER_WORDS.keySet()) + ")\\b)";
    private static final String MONEY_NUM =
            "\\d{1,6}(?:,\\d{3})*(?:\\.\\d{1,2})?(?![\\d.,]*\\d)(?!\\s?-\\s?\\$?\\d)";

    private static final String LIMIT = "(?:(?<strict>less than|under|below"
            + "|fewer than|cheaper than|shorter than|quicker than|faster than)"
            + "|no more than|not more than|no longer than|not longer than"
            + "|not over|not exceeding|within|up to|at most|max(?:imum)?(?: of)?|in|for"
            + "|around|about|roughly|only)?\\s*";
    private static final String LIMIT_END =
            "(?:\\s*(?:(?:or|and) (?:less|under|below)|or cheaper|max(?:imum)?|tops"
                    + "|at most))?";

    private static final Pattern START_OVER = words(
            "start over|new search|start again|reset(?: everything)?"
                    + "|clear (?:everything|all filters)");
    private static final String FORGET =
            "(?:any|no|remove|forget|drop|ignore|clear)(?: the| my| about the)? ";
    private static final Pattern ANY_BUDGET = words(FORGET
            + "(?:budget|price)(?: limit)?|money is no object");
    private static final Pattern ANY_TIME = words(FORGET
            + "(?:cooking )?time(?: limit)?|(?:take|have) (?:my|all the) time");
    private static final Pattern ANY_CUISINE = words(
            "(?:any|all|every) (?:cuisines?|country|countries)|anywhere");
    private static final Pattern ANY_SPICE = words(
            FORGET + "spice (?:level|limit|filter)|any spice");
    private static final Pattern ANY_DIFFICULTY = words(FORGET + "difficulty");

    // "No" and "not" without a restriction
    private static final Pattern IDLE = words(
            "no (?:idea|problem|preferences?|rush|fuss|worries|matter|thanks|clue)"
                    + "|do(?:es)? not (?:know|care|matter)(?: about)?"
                    + "|do not mind(?: \\w+)?|not sure|why not"
                    + "|can not (?:wait|decide|think)"
                    + "|(?:guilt|stress|hassle|trouble|feel) ?-?free");

    private static final Pattern ACTION = words(
            "(?:add|put|remove|delete|empty|clear)\\b[^.;?!]*"
                    + "\\b(?:cart|basket)|check ?out"
                    + "|place (?:an|my|the) order"
                    + "|(?:buy|order|purchase)"
                    + " (?:it|them|this|these|everything|all|now)");
    private static final Pattern SUBSTITUTION = words(
            "substitut\\w*|swap|swapping|replac\\w*|alternatives?(?: to| for)?"
                    + "|instead of|in place of");

    // Facts that the database cannot confirm
    private static final Pattern UNSUPPORTED = words(
            "halal|kosher|muslim|islamic|jewish|hindu|buddhist|keto(?:genic)?|paleo|whole ?30|jain|fodmap"
                    + "|low[ -](?:carb|sodium|salt|fat|calorie|sugar|fodmap)s?"
                    + "|(?:sugar|fat|carb|salt)[ -]free|diabet\\w*|pregnan\\w*"
                    + "|breastfeeding|blood pressure|cholesterol|medical"
                    + "|kidney|anaphyla\\w*|medicat\\w*");

    private static final Pattern MINIMUM = words(
            "(?:(?<!no )(?<!not )(?:more|longer|greater) than|(?<!not )over"
                    + "|above|at least|minimum(?: of)?|min(?: of)?)\\s+"
                    + "(?:\\$\\s?" + MONEY_NUM + "|" + NUM + ")(?:\\s?\\$)?"
                    + "(?:\\s*(?:dollars?|bucks|minutes?|mins?|hours?"
                    + "|people|servings?))?");
    private static final Pattern OTHER_CURRENCY = Pattern.compile(
            "[€£¥₩₹]\\s?\\d[\\d.,]*|\\d[\\d.,]*\\s?(?:[€£¥₩₹]"
                    + "|(?:euros?|eur|gbp|yen|won|pesos?|birr|pounds)\\b)");
    private static final Pattern MONEY = Pattern.compile(
            "(?:\\bbudget\\s*(?:of|is|:)?\\s*)?(?:(?<!\\w)" + LIMIT + ")"
                    + "(?:\\$\\s?(?<a>" + MONEY_NUM + ")|(?<b>" + NUM
                    + ")(?:\\s?(?:dollars?|bucks|usd)\\b"
                    // "20$", but not the first half of "10$-20$" or "20 $30"
                    + "|\\s?\\$(?!\\s?(?:(?:-|to)\\s?)?\\$?\\d)))"
                    + "(?<each>\\s*(?:per|a|/)\\s*(?:person|serving|head|plate)"
                    + "|\\s+each)?" + LIMIT_END + "(?:\\s*budget\\b)?");
    private static final Pattern BUDGET_NUMBER = Pattern.compile(
            "\\bbudget\\s*(?:of|is|:)?\\s*(?:(?<strict>under|below|less than)"
                    + "|no more than|not more than|not over|up to|at most"
                    + "|max(?:imum)?)?\\s*(?<b>" + NUM + ")"
                    // "Budget 30 minutes" is about time.
                    + "(?!\\s*-?\\s*(?:minutes?|mins?|hours?|hrs?|people"
                    + "|persons?|servings?|portions?)\\b)");
    private static final Pattern TIME = Pattern.compile("(?<!\\w)" + LIMIT
            + "(?:(?<h>" + NUM + ")[\\s-]*(?:hours?|hrs?)\\b"
            + "(?:\\s*(?:and\\s*)?(?<hm>" + NUM + ")[\\s-]*(?:minutes?|mins?)\\b"
            + "|(?<half>\\s*and a half))?"
            + "|(?<m>" + NUM + ")[\\s-]*(?:minutes?|mins?)\\b"
            + "|(?<halfhour>half an hour|half hour)"
            + "|(?<hour>an hour)(?<hourhalf> and a half)?)" + LIMIT_END);

    private static final String PEOPLE = "(?:people|persons?|adults?|guests?"
            + "|servings?|portions?|diners?|friends?|kids|children|of us)";
    private static final Pattern SERVINGS = Pattern.compile(
            "\\b(?:for|serves?|serving|feeds?|feeding)\\s+(?:(?:a|my)\\s+)?"
                    + "(?:(?:family|group|party|table)\\s+of\\s+)?(?<a>" + NUM
                    + ")(?:\\s+" + PEOPLE + ")?(?!\\s*(?:pot|pan|dish|bowl"
                    + "|night|evening|day|week|meal|recipe)\\w*)(?!\\w)"
                    + "|(?<b>" + NUM + ")[\\s-]+" + PEOPLE + "\\b"
                    + "|\\b(?:family|group|party) of (?<c>" + NUM + ")");
    private static final Pattern ONE_PERSON = words(
            "just(?: for)? me|only(?: for)? me|for myself|by myself");

    private static final String NOT_WORDS =
            "(?:not|no|non|nothing|never|without|avoid|hates?|dislikes?)";
    private static final String BETWEEN = "(?:[\\s-]+(?:eat|like|want|handle"
            + "|have|tolerate|do|too|very|so|that|any|anything|really|overly"
            + "|super|much|stand|be|a|fan|of|it|make|cook)){0,4}[\\s-]+";
    private static final Pattern LESS_SPICY = words("less spic[ey]\\w*|milder");
    private static final Pattern NOT_SPICY = words(
            NOT_WORDS + BETWEEN + "spic(?:y|e|es|iness)|mild(?:ly)?(?: spicy)?");
    private static final Pattern VERY_SPICY = words(
            "(?:very|extra|super|really|extremely) spicy|fiery");
    private static final Pattern MEDIUM_SPICY = words(
            "(?:medium|moderately|a (?:bit|little)|slightly)[ -]"
                    + "(?:spicy|spice|heat)");
    private static final Pattern SPICY = words("spicy|spicier");

    private static final String HARD_WORDS =
            "(?:hard|difficult|complicated|complex|challenging|challenge)";
    private static final Pattern NOT_HARD = words(
            NOT_WORDS + BETWEEN + HARD_WORDS);
    private static final Pattern NOT_EASY = words(
            NOT_WORDS + BETWEEN + "(?:easy|simple)");
    private static final Pattern EASY = words(
            "easy|easier|easily|simple|simpler|beginners?(?:[ -]friendly)?"
                    + "|effortless");
    private static final Pattern MEDIUM = words(
            "(?:medium|intermediate)(?: difficulty| level)?");
    private static final Pattern HARD = words(
            HARD_WORDS + "(?![ -]?boiled)|advanced");
    private static final Pattern QUICK = words("quick|quickly|quicker|fast");
    private static final int QUICK_MINUTES = 30;

    private static final String MY_CART =
            "(?:(?:my|the|this) )?(?:current )?(?:shopping )?(?:cart|basket)";
    private static final Pattern NO_CART = words(
            "(?:without|ignor(?:e|ing)|not|forget|exclud(?:e|ing))"
                    + "(?: (?:use|using|from|with))* " + MY_CART);
    private static final Pattern CART = words(
            "(?:(?:using|use|with|from|in|on|based on|includ(?:e|ing)|what is"
                    + "|what i have|the (?:items|ingredients|things|food)) )*"
                    + MY_CART);

    private static final Pattern NO_DIET = words(
            "(?:non|not)[ -](?:a |necessarily |be )?(?:vegetarian|vegan)");
    private static final String ONLY_EAT =
            "(?:(?:(?:only|just) (?:eat|eats|eating)"
                    + "|(?:eat|eats|eating) (?:only|just)|strictly) )?";
    private static final Pattern VEGAN = words(
            ONLY_EAT + "(?:vegans?|plant[ -]based|no animal products?"
                    + "|without animal products?)");
    private static final Pattern VEGETARIAN = words(
            ONLY_EAT + "(?:vegetarians?|veggie|meatless|meat[ -]free)");
    private static final Pattern PESCATARIAN = words(
            ONLY_EAT + "(?:pescatarians?|pescetarians?)");
    private static final Pattern CELIAC = words("(?:celiac|coeliac)(?: disease)?");

    private static final Pattern EXCLUDE = words(
            "(?:allerg(?:ic|y|ies) to|allergies(?=:)|intoleran(?:t|ce) (?:to|of)|sensitive to"
                    + "|without|exclud(?:e|ing)|except(?: for)?|anything but"
                    + "|nothing with|avoid(?:ing)?|no more|no|neither|zero"
                    + "|(?:stay|keep) away from|(?:stay|steer) clear of"
                    + "|cut(?:ting)? out|gave up|giving up|minus"
                    + "|(?:not|never)(?: (?:eat|eats|like|want|use|include|have"
                    + "|contain|do|put|add|touch|tolerate|consume|be|stand"
                    + "|a fan of|into))*"
                    + "|free (?:of|from)|hates?|dislikes?|skip|leave out|hold"
                    + "|remove)"
                    + "(?:\\s+(?:any|the|all|of|to|eat|eating|using|with"
                    + "|containing|contain|a|an|foods?|kind|made))*");
    private static final Pattern BEFORE_RESTRICTION = words(
            "allergy|allergies|allergic|intolerance|intolerant|free");
    private static final Pattern RESTRICTION_LEFT = words(
            "no|non|not|none|neither|nor|without|avoid\\w*|exclud\\w*|except"
                    + "|never|allerg\\w*|intoleran\\w*|diets?|dietary"
                    + "|restrict\\w*|religio\\w*|forbidden|zero"
                    + "|makes? (?:me|him|her|us|them) (?:sick|ill)"
                    + "|react(?:s|ions?)? to|sensitiv\\w*|kills?|deadly|die"
                    + "|epipen|doctor|(?:is|are) (?:off|out)|off limits"
                    + "|off the (?:table|menu)|less (?:salt|sugar|fat)"
                    // "I only eat fish" excludes everything else.
                    + "|(?:only|just) (?:eat|eats|eating)"
                    + "|(?:eat|eats|eating) (?:only|just)|strictly"
                    // Nobody asks for these on purpose
                    + "|gluten|dairy|lactose|allergens?"
                    // "Without" in Spanish, French, German, Italian, Portuguese
                    + "|sin|sans|ohne|senza|sem");
    private static final Pattern NUMBER_LEFT = Pattern.compile(
            "(?:(?:\\w+\\s+){0,2})[$-]?\\d[\\d.,-]*(?:\\s+\\w+)?");

    private static final Pattern AT_HOME = words(
            "i (?:already |only |just )?(?:have|got)|i have got|at home"
                    + "|in my (?:fridge|freezer|pantry|kitchen)|left ?overs?"
                    + "|use up|(?:make|cook|do) with");
    private static final Pattern ALSO = words("also|as well|too|add");
    private static final Pattern INSTEAD = words("instead");

    private static final Pattern WORD =
            Pattern.compile("[\\p{L}\\p{M}\\p{N}']+");
    private static final Pattern LIST_SEPARATOR = Pattern.compile(
            "\\s*(?:,\\s*(?:and|or|nor)?|/|\\b(?<and>and|plus)\\b"
                    + "|\\b(?:or|nor)\\b)\\s*(?:(?:any|no|also|the|to)\\s+)*");

    // Misspelled restrictions are corrected, because missing one is worse.
    private static final List<String> SPELLING = List.of("vegetarian",
            "pescatarian", "gluten", "shellfish", "peanut", "allergic",
            "allergy", "without", "kosher", "seafood");

    // Words without meaning for a search
    private static final Set<String> FILLER = Set.of(("""
            a an the and or but with for from of in on at to into by as is are
            was be been am it its it's this that these those there here some any
            all every each i i'm i'd i've i'll me my mine we we're us our you
            your he she they them his her their what what's which who when where
            how why can could will would should shall may might must do does did
            done doing have has had having get got go going let let's make makes
            making made cook cooks cooking cooked prepare want wants wanted need
            needs like likes love loves please thanks thank hi hello hey help
            find show give tell suggest recommend recommendation recommendations
            looking look search searching try trying something anything
            everything thing things stuff food foods dish dishes meal meals
            recipe recipes cuisine cuisines dinner dinners lunch supper tonight
            today tomorrow night evening week weekend eat eating idea ideas good
            great nice best tasty delicious yummy really very so just also too
            only then now maybe perhaps kind type sort more other another
            different instead use using used include includes including contain
            contains containing ingredient ingredients item items cost costs
            price budget cheap cheaper time long than if about up out over under
            less level difficulty option options serve serves serving servings
            people person family friends household change set switch keep
            take takes kid kids child children son daughter wife husband
            home fridge pantry kitchen freezer already new free surprise""")
            .trim().split("\\s+"));

    // Filler that still helps the search by meaning, as in "comfort food"
    private static final Set<String> CONTEXT = Set.of("food", "foods", "dish",
            "dishes", "meal", "meals", "dinner", "lunch", "supper", "night",
            "evening", "weekend", "for", "a", "an", "the", "with", "and", "or",
            "of", "in", "on", "from", "to", "like");
    // These are only useful between other words.
    private static final Pattern LOOSE_ENDS = Pattern.compile(
            "^(?:(?:a|an|the|with|and|or|for|of|in|on|from|to|like|food|foods"
                    + "|dish|dishes|meal|meals|dinner|lunch|supper) )+"
                    + "|(?: (?:a|an|the|with|and|or|for|of|in|on|from|to"
                    + "|like))+$");

    static boolean isFiller(String word)
    {
        return FILLER.contains(word);
    }

    private static Pattern words(String expression)
    {
        return Pattern.compile("(?<![\\w'])(?:" + expression + ")(?![\\w'])");
    }

    // ==========================================
    // STATE
    // ==========================================

    private final ChefVocabulary vocabulary;
    private final CriteriaDraft draft;
    private final List<Clarification> clarifications = new ArrayList<>();
    private final Set<String> unusedFoods = new LinkedHashSet<>();
    private final Set<String> wantedUnusedFoods = new LinkedHashSet<>();
    private final Set<Integer> possiblyAtHome = new TreeSet<>();
    private boolean allergyMentioned;
    private boolean understood;
    private String text;

    private ChefMessageParser(ChefVocabulary vocabulary, ChefCriteriaDto start)
    {
        this.vocabulary = vocabulary;
        this.draft = new CriteriaDraft(start);
    }

    /**
     * Reads a message, such as "Korean, under $30, less than 40 minutes".
     * "Under $30" becomes a limit of 29.99, and "less than 40 minutes" becomes 39.
     *
     * @param message    the customer's text
     * @param start      the filters that are already active, which the message
     *                   can change
     * @param vocabulary the ingredients, tags and cuisines from the database
     * @return the filters, the words left for text search, and any questions
     */
    static Parsed parse(
            String message, ChefCriteriaDto start, ChefVocabulary vocabulary)
    {
        var parser = new ChefMessageParser(vocabulary, start);
        parser.text = parser.clean(message);
        parser.readMessage();

        return new Parsed(parser.draft.toDto(),
                List.copyOf(parser.clarifications),
                parser.unusedFoods, parser.wantedUnusedFoods,
                parser.possiblyAtHome,
                parser.allergyMentioned, parser.understood);
    }

    private void readMessage()
    {
        if (take(START_OVER))
        {
            clearDraft();
        }

        if (find(ACTION) instanceof MatchResult action)
        {
            ask(ClarificationReason.ACTION_NOT_SUPPORTED, action.group(),
                    "I can only suggest recipes. Use the buttons on a recipe "
                            + "to change your cart, or go to checkout.");
            return;
        }

        if (readSubstitution())
        {
            return;
        }

        readResets();
        take(IDLE);
        readNumbers();
        readSpiceAndDifficulty();

        if (take(NO_CART))
        {
            draft.useCart = false;
        }
        else if (take(CART))
        {
            draft.useCart = true;
        }

        for (MatchResult found : takeAll(UNSUPPORTED))
        {
            ask(ClarificationReason.UNSUPPORTED_RESTRICTION, found.group(),
                    "We do not have verified data for \"" + found.group()
                            + "\", so I cannot filter by it. Please check "
                            + "product labels, or name ingredients to avoid.");
        }

        readDiets();
        readExclusions();
        readWishes();
        askAboutLeftovers();
        rejectConflicts();
    }

    // ==========================================
    // TEXT
    // ==========================================

    private String clean(String message)
    {
        String result = Normalizer.normalize(message, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[’‘`´]", "'")
                .replaceAll("[«»§\\p{Cntrl}]", " ");
        // "jalapeño" and "jalapeno" are the same word.
        result = Normalizer.normalize(
                Normalizer.normalize(result, Normalizer.Form.NFD)
                        .replaceAll("[\\u0300-\\u036f]", ""),
                Normalizer.Form.NFC);
        // One word for every kind of "not"
        result = result.replaceAll("\\b(do|does|is|are|did|would|should|must)"
                        + "n'?t\\b", "$1 not")
                .replaceAll("\\b(?:can't|cant|cannot)\\b", "can not")
                .replaceAll("\\bwon'?t\\b", "will not")
                .replaceAll("\\bwhat's\\b", "what is")
                .replaceAll("\\bw/o(?:ut)?\\b", "without")
                .replaceAll("\\bw/", "with ")
                .replaceAll("\\b(\\p{L}{3,})free\\b", "$1-free")
                .replaceAll("\\bi've\\b", "i have")
                .replace("&", " and ")
                .replaceAll("\\s+", " ").strip();

        return WORD.matcher(result).replaceAll(match ->
                Matcher.quoteReplacement(correct(match.group())));
    }

    private static String correct(String word)
    {
        return SPELLING.stream()
                .filter(known -> word.length() >= 5
                        && distance(word, known) <= (known.length() > 8 ? 2 : 1)
                        && !word.equals(known + "s"))
                .findFirst().orElse(word);
    }

    // Edits needed to turn one word into the other. A swap counts as one.
    private static int distance(String a, String b)
    {
        int[][] edits = new int[a.length() + 1][b.length() + 1];

        for (int i = 0; i <= a.length(); i++)
        {
            for (int j = 0; j <= b.length(); j++)
            {
                if (i == 0 || j == 0)
                {
                    edits[i][j] = i + j;
                    continue;
                }

                int change = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                edits[i][j] = Math.min(edits[i - 1][j - 1] + change,
                        Math.min(edits[i - 1][j], edits[i][j - 1]) + 1);

                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2)
                        && a.charAt(i - 2) == b.charAt(j - 1))
                {
                    edits[i][j] = Math.min(
                            edits[i][j], edits[i - 2][j - 2] + 1);
                }
            }
        }

        return edits[a.length()][b.length()];
    }

    private MatchResult find(Pattern pattern)
    {
        Matcher matcher = pattern.matcher(text);

        return matcher.find() ? matcher.toMatchResult() : null;
    }

    private List<MatchResult> takeAll(Pattern pattern)
    {
        List<MatchResult> found = pattern.matcher(text).results().toList();
        text = pattern.matcher(text).replaceAll(GAP);

        return found;
    }

    private boolean take(Pattern pattern)
    {
        return !takeAll(pattern).isEmpty();
    }

    private void cut(int start, int end)
    {
        text = text.substring(0, start) + GAP + text.substring(end);
    }

    private void ask(ClarificationReason reason, String term, String message,
                     Option... options)
    {
        clarifications.add(new Clarification(reason,
                term == null ? null : term.strip(), message, List.of(options)));
    }

    // An answer that starts from what is already understood
    private Option option(String label, Consumer<CriteriaDraft> change)
    {
        CriteriaDraft copy = new CriteriaDraft(draft.toDto());
        change.accept(copy);

        return new Option(label, copy.toDto());
    }

    // ==========================================
    // CHANGES TO EARLIER WISHES
    // ==========================================

    // Keeps the confirmed ingredients: the customer's kitchen did not change.
    private void clearDraft()
    {
        draft.countryIds.clear();
        draft.excludedCountryIds.clear();
        draft.maxBudget = null;
        draft.maxTotalMinutes = null;
        draft.servings = null;
        draft.includedIngredients.clear();
        draft.excludedIngredientIds.clear();
        draft.excludedTags.clear();
        draft.diets.clear();
        draft.setSpice(null, null);
        draft.difficulties.clear();
        draft.useCart = false;
        draft.searchText = null;
    }

    private void readResets()
    {
        if (take(ANY_BUDGET))
        {
            draft.maxBudget = null;
        }

        if (take(ANY_TIME))
        {
            draft.maxTotalMinutes = null;
        }

        if (take(ANY_CUISINE))
        {
            draft.countryIds.clear();
        }

        if (take(ANY_SPICE))
        {
            draft.setSpice(null, null);
        }

        if (take(ANY_DIFFICULTY))
        {
            draft.difficulties.clear();
        }
    }

    private boolean readSubstitution()
    {
        MatchResult keyword = find(SUBSTITUTION);

        if (keyword == null)
        {
            return false;
        }

        List<Found<Unwanted>> after = findAll(
                keyword.end(), text.length(), vocabulary::unwanted);
        List<Found<Unwanted>> named = after.isEmpty()
                ? findAll(0, text.length(), vocabulary::unwanted)
                : after;

        if (named.isEmpty())
        {
            take(SUBSTITUTION);
            return false;
        }

        Unwanted original = named.getFirst().item();

        // "Japanese instead of Korean" is about cuisines.
        if (original.ingredientIds().isEmpty() && original.tags().isEmpty()
                && !original.countryIds().isEmpty())
        {
            draft.countryIds.removeAll(original.countryIds());
            cut(keyword.start(), named.getFirst().end());
            return false;
        }

        ask(ClarificationReason.SUBSTITUTION_NOT_VERIFIED, original.word(),
                "We do not have a verified substitute for " + original.word()
                        + ". I can look for recipes that do not use it.",
                option("Recipes without " + original.word(),
                        copy -> exclude(copy, original)));
        return true;
    }

    // ==========================================
    // NUMBERS
    // ==========================================

    private void readNumbers()
    {
        for (MatchResult found : takeAll(OTHER_CURRENCY))
        {
            ask(ClarificationReason.UNSUPPORTED_LIMIT, found.group(),
                    "Our prices are in US dollars. What is your budget in $?");
        }

        for (MatchResult found : takeAll(MINIMUM))
        {
            ask(ClarificationReason.UNSUPPORTED_LIMIT, found.group(),
                    "I can filter by an upper limit only, not by a minimum.");
        }

        Set<BigDecimal> budgets = new LinkedHashSet<>();

        for (MatchResult found : takeAll(MONEY))
        {
            if (found.group("each") != null)
            {
                ask(ClarificationReason.UNSUPPORTED_LIMIT, found.group(),
                        "What is your budget for the whole recipe? Groceries "
                                + "are sold in packages, so I compare totals.");
                continue;
            }

            budgets.add(limit(found, found.group("a") != null ? "a" : "b",
                    new BigDecimal("0.01")));
        }

        takeAll(BUDGET_NUMBER).forEach(found ->
                budgets.add(limit(found, "b", new BigDecimal("0.01"))));

        BigDecimal budget = single(budgets, "0.01", "10000", "budgets",
                "$0.01 to $10,000");

        if (budget != null)
        {
            draft.maxBudget = budget;
        }

        Set<BigDecimal> times = new LinkedHashSet<>();
        takeAll(TIME).forEach(found -> times.add(minutes(found)));
        BigDecimal time = single(times, "1", "1440", "cooking times",
                "1 to 1440 minutes");

        if (time != null)
        {
            draft.maxTotalMinutes = time.intValue();
        }

        Set<BigDecimal> people = new LinkedHashSet<>();

        for (MatchResult found : takeAll(SERVINGS))
        {
            people.add(number(found.group("a") != null ? found.group("a")
                    : found.group("b") != null ? found.group("b")
                    : found.group("c")));
        }

        if (take(ONE_PERSON))
        {
            people.add(BigDecimal.ONE);
        }

        BigDecimal servings = single(people, "1", "100", "numbers of servings",
                "1 to 100 servings");

        if (servings != null && servings.stripTrailingZeros().scale() > 0)
        {
            ask(ClarificationReason.UNSUPPORTED_LIMIT, servings.toString(),
                    "How many servings do you need? Use a whole number.");
        }
        else if (servings != null)
        {
            draft.servings = servings.intValue();
        }
    }

    private static BigDecimal number(String word)
    {
        return NUMBER_WORDS.containsKey(word)
                ? BigDecimal.valueOf(NUMBER_WORDS.get(word))
                : new BigDecimal(word.replace(",", ""));
    }

    // "Under $20" does not include $20. "Up to $20" does.
    private static BigDecimal limit(
            MatchResult found, String group, BigDecimal step)
    {
        BigDecimal value = number(found.group(group));

        return found.group("strict") == null ? value : value.subtract(step);
    }

    private static BigDecimal minutes(MatchResult found)
    {
        BigDecimal minutes;

        if (found.group("m") != null)
        {
            minutes = number(found.group("m"));
        }
        else if (found.group("halfhour") != null)
        {
            minutes = BigDecimal.valueOf(30);
        }
        else
        {
            boolean half = found.group("half") != null
                    || found.group("hourhalf") != null;
            minutes = (found.group("hour") != null
                    ? BigDecimal.ONE
                    : number(found.group("h")))
                    .multiply(BigDecimal.valueOf(60))
                    .add(BigDecimal.valueOf(half ? 30 : 0))
                    .add(found.group("hm") == null
                            ? BigDecimal.ZERO
                            : number(found.group("hm")));
        }

        return found.group("strict") == null
                ? minutes
                : minutes.subtract(BigDecimal.ONE);
    }

    private BigDecimal single(Set<BigDecimal> values, String min, String max,
                              String name, String range)
    {
        if (values.size() > 1)
        {
            ask(ClarificationReason.CONFLICT, null, "You gave different "
                    + name + ". Which one should I use?");
            return null;
        }

        for (BigDecimal value : values)
        {
            if (value.compareTo(new BigDecimal(min)) < 0
                    || value.compareTo(new BigDecimal(max)) > 0)
            {
                ask(ClarificationReason.UNSUPPORTED_LIMIT, null,
                        "I can use values from " + range + ".");
                return null;
            }

            return value;
        }

        return null;
    }

    // ==========================================
    // SPICE, DIFFICULTY AND DIETS
    // ==========================================

    private void readSpiceAndDifficulty()
    {
        if (take(LESS_SPICY))
        {
            draft.setSpice(null, 2);
        }
        else if (take(NOT_SPICY))
        {
            draft.setSpice(null, 1);
        }
        else if (take(VERY_SPICY))
        {
            draft.setSpice(4, null);
        }
        else if (take(MEDIUM_SPICY))
        {
            draft.setSpice(2, 3);
        }
        else if (take(SPICY))
        {
            draft.setSpice(3, null);
        }

        Set<Difficulty> found = EnumSet.noneOf(Difficulty.class);

        if (take(NOT_HARD))
        {
            found.addAll(Set.of(Difficulty.EASY, Difficulty.MEDIUM));
        }

        if (take(NOT_EASY))
        {
            found.addAll(Set.of(Difficulty.MEDIUM, Difficulty.HARD));
        }

        if (take(EASY))
        {
            found.add(Difficulty.EASY);
        }

        if (take(MEDIUM))
        {
            found.add(Difficulty.MEDIUM);
        }

        if (take(HARD))
        {
            found.add(Difficulty.HARD);
        }

        if (!found.isEmpty())
        {
            draft.difficulties.clear();
            draft.difficulties.addAll(found);
        }

        if (find(words(NOT_WORDS + BETWEEN + "(?:quick|quickly|fast)")) == null
                && take(QUICK))
        {
            draft.maxTotalMinutes = draft.maxTotalMinutes == null
                    ? QUICK_MINUTES
                    : Math.min(draft.maxTotalMinutes, QUICK_MINUTES);
        }
    }

    private void readDiets()
    {
        if (take(NO_DIET))
        {
            draft.diets.clear();
        }

        Set<Diet> found = EnumSet.noneOf(Diet.class);

        if (take(VEGAN))
        {
            found.add(Diet.VEGAN);
        }

        if (take(VEGETARIAN))
        {
            found.add(Diet.VEGETARIAN);
        }

        if (take(PESCATARIAN))
        {
            found.add(Diet.PESCATARIAN);
        }

        if (!found.isEmpty())
        {
            draft.diets.clear();
            draft.diets.addAll(found);
        }

        if (take(CELIAC))
        {
            allergyMentioned = true;
            draft.excludedTags.add(DietaryTag.GLUTEN);
        }
    }

    // ==========================================
    // EXCLUSIONS
    // ==========================================

    private void readExclusions()
    {
        for (MatchResult intro = find(EXCLUDE); intro != null;
             intro = find(EXCLUDE))
        {
            allergyMentioned |= intro.group().matches(".*(allerg|intoleran).*");
            int end = readUnwantedList(intro.end(), allergyMentioned);

            if (end == intro.end())
            {
                end = askAboutRestriction(intro.start(), intro.end());
            }

            cut(intro.start(), end);
        }

        // "Nut allergy", "dairy and gluten free"
        for (MatchResult word = find(BEFORE_RESTRICTION); word != null;
             word = find(BEFORE_RESTRICTION))
        {
            boolean free = word.group().equals("free");
            allergyMentioned |= !free;
            int start = readUnwantedListBefore(word.start());

            if (start == word.start() && (!free
                    || text.substring(0, start).endsWith("-")))
            {
                start = text.lastIndexOf(' ', Math.max(0, start - 2)) + 1;
                askAboutRestriction(start, start);
            }

            cut(start, word.end());
        }
    }

    // Reads "pork, beef or eggs" and returns where the list ends.
    private int readUnwantedList(int position, boolean allergy)
    {
        int end = position;
        int next = skipSpace(position);
        boolean afterOr = true;
        boolean afterComma = false;
        Unwanted previous = null;

        while (true)
        {
            Found<Unwanted> found = findAt(next, vocabulary::unwanted);

            if (found == null || !afterOr
                    && startsNewWish(previous, found, allergy || !afterComma))
            {
                return end;
            }

            previous = found.item();

            exclude(draft, found.item());
            end = found.end();
            Matcher separator = LIST_SEPARATOR.matcher(text)
                    .region(end, text.length());

            if (!separator.lookingAt())
            {
                return end;
            }

            next = separator.end();
            afterComma = separator.group().strip().equals(",");
            afterOr = separator.group("and") == null && !afterComma;

            // "No pork or quail": the unknown word belongs to the list too.
            if (findAt(next, vocabulary::unwanted) == null)
            {
                Matcher word = WORD.matcher(text).region(next, text.length());

                if (word.lookingAt() && !FILLER.contains(word.group())
                        && (separator.group("and") == null
                            || endsClause(word.end())))
                {
                    return askAboutRestriction(next, next);
                }

                return end;
            }
        }
    }

    // "No pork, chicken soup" and "no nuts, Chinese food" change the subject.
    // In an allergy or after "and", a food always counts as unwanted.
    private boolean startsNewWish(
            Unwanted previous, Found<Unwanted> next, boolean strict)
    {
        if (previous.countryIds().isEmpty()
                != next.item().countryIds().isEmpty())
        {
            return true;
        }

        Matcher word = WORD.matcher(text)
                .region(skipSpace(next.end()), text.length());

        return !strict && word.lookingAt()
                && !FILLER.contains(word.group())
                && !LIST_SEPARATOR.matcher(text)
                        .region(next.end(), text.length()).lookingAt();
    }

    private int readUnwantedListBefore(int position)
    {
        int start = position;

        while (true)
        {
            Found<Unwanted> found = findBefore(start);

            if (found == null)
            {
                return start;
            }

            exclude(draft, found.item());
            start = found.start();
            Matcher separator = Pattern.compile("(?:,\\s*|\\s+)(?:and|or)?\\s*$")
                    .matcher(text.substring(0, start));

            if (!separator.find() || separator.group().isBlank()
                    || findBefore(separator.start()) == null)
            {
                return start;
            }

            start = separator.start();
        }
    }

    // Asks about the next words and returns where they end.
    private int askAboutRestriction(int introStart, int from)
    {
        Matcher word = WORD.matcher(text);
        int end = from;

        for (int count = 0; count < 2 && word.find(end)
                && text.substring(end, word.start()).isBlank(); count++)
        {
            end = word.end();
        }

        String term = text.substring(introStart, end).strip();
        ask(ClarificationReason.UNRESOLVED_RESTRICTION, term,
                "I do not know which ingredients \"" + term + "\" covers, so "
                        + "I stopped instead of ignoring it. Which "
                        + "ingredients should I avoid?");
        return end;
    }

    private void exclude(CriteriaDraft target, Unwanted unwanted)
    {
        target.excludedIngredientIds.addAll(unwanted.ingredientIds());
        target.excludedTags.addAll(unwanted.tags());
        target.excludedCountryIds.addAll(unwanted.countryIds());
        target.countryIds.removeAll(unwanted.countryIds());

        if (unwanted.ingredientIds().isEmpty() && unwanted.tags().isEmpty()
                && unwanted.countryIds().isEmpty())
        {
            unusedFoods.add(unwanted.word());
        }
    }

    // ==========================================
    // WISHES
    // ==========================================

    private void readWishes()
    {
        boolean also = find(ALSO) != null;
        boolean atHome = find(AT_HOME) != null;
        Set<Integer> countries = new TreeSet<>();
        Set<Set<Integer>> groups = new LinkedHashSet<>();
        // What the text search uses: the wishes stay in, the rest is gone.
        StringBuilder search = new StringBuilder();
        boolean hasOtherWords = false;
        int position = 0;
        Matcher word = WORD.matcher(text);

        while (word.find(position))
        {
            Found<Wanted> food = findAt(word.start(), vocabulary::wanted);
            Found<Cuisine> cuisine = findAt(word.start(), vocabulary::cuisine);

            if (food != null && (cuisine == null || food.end() >= cuisine.end()))
            {
                position = food.end();
                search.append(text, food.start(), food.end()).append(' ');

                if (food.item().ingredientIds().isEmpty())
                {
                    unusedFoods.add(food.item().word());
                    wantedUnusedFoods.add(food.item().word());
                }
                else
                {
                    groups.add(new TreeSet<>(food.item().ingredientIds()));
                }
            }
            else if (cuisine != null)
            {
                position = cuisine.end();
                countries.addAll(cuisine.item().countryIds());

                if (cuisine.item().countryIds().isEmpty())
                {
                    askAboutCuisine(cuisine.item().word());
                }
            }
            else
            {
                position = word.end();

                boolean filler = FILLER.contains(word.group());

                if (!RESTRICTION_LEFT.matcher(word.group()).matches()
                        && (!filler || CONTEXT.contains(word.group())))
                {
                    hasOtherWords |= !filler;
                    search.append(word.group()).append(' ');
                }
            }
        }

        // A gap means that an earlier rule recognized something.
        understood = text.contains(GAP.strip()) || hasOtherWords
                || !countries.isEmpty() || !groups.isEmpty()
                || !unusedFoods.isEmpty();

        if (!countries.isEmpty())
        {
            if (!also)
            {
                draft.countryIds.clear();
            }

            draft.countryIds.addAll(countries);
            draft.excludedCountryIds.removeAll(countries);
        }

        if (!groups.isEmpty() && find(INSTEAD) != null)
        {
            draft.includedIngredients.clear();
        }

        groups.stream().limit(20).forEach(draft.includedIngredients::add);

        if (atHome)
        {
            groups.forEach(possiblyAtHome::addAll);
        }

        if (hasOtherWords)
        {
            draft.searchText = LOOSE_ENDS.matcher(search.toString().strip())
                    .replaceAll("");
        }
    }

    private void askAboutCuisine(String word)
    {
        ask(ClarificationReason.CUISINE_NOT_AVAILABLE, word,
                "We do not have recipes for this cuisine yet: " + word + ".",
                cuisineOptions());
    }

    private Option[] cuisineOptions()
    {
        return cuisineOptions(vocabulary, draft.toDto());
    }

    static Option[] cuisineOptions(
            ChefVocabulary vocabulary, ChefCriteriaDto start)
    {
        return vocabulary.countries().stream()
                .map(country ->
                {
                    CriteriaDraft copy = new CriteriaDraft(start);
                    copy.countryIds.clear();
                    copy.countryIds.add(country.countryId());
                    return new Option(country.cuisineName(), copy.toDto());
                })
                .toArray(Option[]::new);
    }

    // ==========================================
    // SAFETY CHECKS
    // ==========================================

    private void askAboutLeftovers()
    {
        MatchResult restriction = find(RESTRICTION_LEFT);

        if (restriction != null)
        {
            askAboutRestriction(restriction.start(), restriction.end());
        }

        MatchResult number = find(NUMBER_LEFT);

        if (number != null)
        {
            ask(ClarificationReason.AMBIGUOUS_LIMIT, number.group(),
                    "What does the number mean? For example, write \"under "
                            + "$30\", \"30 minutes\" or \"for 4 people\".");
        }
    }

    // A wish never cancels a restriction. The customer decides.
    private void rejectConflicts()
    {
        Set<DietaryTag> hidden = CriteriaDraft.hiddenTags(draft.toDto());

        for (Set<Integer> group : List.copyOf(draft.includedIngredients))
        {
            boolean blocked = group.stream().allMatch(id ->
                    draft.excludedIngredientIds.contains(id)
                            || !Collections.disjoint(
                                    vocabulary.tagsOf(id), hidden));

            if (!blocked)
            {
                continue;
            }

            draft.includedIngredients.remove(group);
            String names = String.join(" or ", group.stream()
                    .map(vocabulary::ingredientName).toList());
            ask(ClarificationReason.CONFLICT, names,
                    "You asked for " + names + ", but your filters exclude it.",
                    option("Keep my filters", copy -> { }),
                    option("Allow " + names, copy -> allow(copy, group)));
        }
    }

    private void allow(CriteriaDraft copy, Set<Integer> group)
    {
        Set<DietaryTag> groupTags = EnumSet.noneOf(DietaryTag.class);
        group.forEach(id -> groupTags.addAll(vocabulary.tagsOf(id)));
        copy.excludedIngredientIds.removeAll(group);
        copy.excludedTags.removeAll(groupTags);
        copy.diets.removeIf(diet ->
                !Collections.disjoint(diet.hiddenTags(), groupTags));
        copy.includedIngredients.add(group);
    }

    // ==========================================
    // PHRASES IN THE TEXT
    // ==========================================

    private record Found<T>(T item, int start, int end)
    {
    }

    // The longest known phrase that starts here, or null
    private <T> Found<T> findAt(
            int start, Function<String, Optional<T>> lookup)
    {
        List<Integer> ends = new ArrayList<>();
        Matcher word = WORD.matcher(text);
        int position = start;

        while (ends.size() < ChefVocabulary.MAX_WORDS && word.find(position)
                && (ends.isEmpty()
                    ? word.start() == start
                    : text.substring(position, word.start()).matches("[ -]")))
        {
            position = word.end();
            ends.add(position);
        }

        for (int end : ends.reversed())
        {
            Optional<T> item = lookup.apply(ChefVocabulary.normalize(
                    text.substring(start, end)));

            if (item.isPresent())
            {
                return new Found<>(item.get(), start, end);
            }
        }

        return null;
    }

    // The longest known phrase that ends here, or null
    private Found<Unwanted> findBefore(int end)
    {
        String before = text.substring(0, end).replaceAll("[ -]+$", "");
        List<Integer> starts = new ArrayList<>();
        WORD.matcher(before).results().forEach(word ->
                starts.add(word.start()));

        for (int start : starts.subList(Math.max(0,
                starts.size() - ChefVocabulary.MAX_WORDS), starts.size()))
        {
            Found<Unwanted> found = findAt(start, vocabulary::unwanted);

            if (found != null && found.end() == before.length())
            {
                return found;
            }
        }

        return null;
    }

    private <T> List<Found<T>> findAll(
            int from, int to, Function<String, Optional<T>> lookup)
    {
        List<Found<T>> all = new ArrayList<>();
        Matcher word = WORD.matcher(text);
        int position = from;

        while (position < to && word.find(position))
        {
            Found<T> found = findAt(word.start(), lookup);
            position = found == null ? word.end() : found.end();

            if (found != null)
            {
                all.add(found);
            }
        }

        return all;
    }

    private int skipSpace(int position)
    {
        while (position < text.length()
                && " -:".indexOf(text.charAt(position)) >= 0)
        {
            position++;
        }

        return position;
    }

    private boolean endsClause(int position)
    {
        int next = skipSpace(position);

        return next == text.length() || ".,;!?§".indexOf(text.charAt(next)) >= 0;
    }
}
