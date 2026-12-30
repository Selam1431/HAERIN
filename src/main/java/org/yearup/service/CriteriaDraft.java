package org.yearup.service;

import org.yearup.models.DietaryTag;
import org.yearup.models.Diet;
import org.yearup.models.Difficulty;
import org.yearup.models.dto.ChefCriteriaDto;
import org.yearup.models.dto.ChefCriteriaDto.IngredientGroup;

import java.math.BigDecimal;
import java.util.*;

// Criteria while they are being changed. Starts as a copy of the last ones.
final class CriteriaDraft
{
    final Set<Integer> countryIds;
    final Set<Integer> excludedCountryIds;
    BigDecimal maxBudget;
    Integer maxTotalMinutes;
    Integer servings;
    final Set<Set<Integer>> includedIngredients = new LinkedHashSet<>();
    final Set<Integer> excludedIngredientIds;
    final Set<DietaryTag> excludedTags;
    final Set<Diet> diets;
    Integer minSpiceLevel;
    Integer maxSpiceLevel;
    final Set<Difficulty> difficulties;
    boolean useCart;
    final Set<Integer> confirmedIngredientIds;
    String searchText;

    CriteriaDraft(ChefCriteriaDto start)
    {
        countryIds = new TreeSet<>(start.countryIds());
        excludedCountryIds = new TreeSet<>(start.excludedCountryIds());
        maxBudget = start.maxBudget();
        maxTotalMinutes = start.maxTotalMinutes();
        servings = start.servings();
        start.includedIngredients().forEach(group ->
                includedIngredients.add(new TreeSet<>(group.anyOf())));
        excludedIngredientIds = new TreeSet<>(start.excludedIngredientIds());
        excludedTags = new TreeSet<>(start.excludedTags());
        diets = new TreeSet<>(start.diets());
        minSpiceLevel = start.minSpiceLevel();
        maxSpiceLevel = start.maxSpiceLevel();
        difficulties = new TreeSet<>(start.difficulties());
        useCart = start.useCart();
        confirmedIngredientIds = new TreeSet<>(start.confirmedIngredientIds());
        searchText = start.searchText();
    }

    ChefCriteriaDto toDto()
    {
        return new ChefCriteriaDto(
                List.copyOf(countryIds),
                List.copyOf(excludedCountryIds),
                maxBudget,
                maxTotalMinutes,
                servings,
                includedIngredients.stream()
                        .map(ids -> new IngredientGroup(List.copyOf(ids)))
                        .toList(),
                List.copyOf(excludedIngredientIds),
                List.copyOf(excludedTags),
                List.copyOf(diets),
                minSpiceLevel,
                maxSpiceLevel,
                List.copyOf(difficulties),
                useCart,
                List.copyOf(confirmedIngredientIds),
                searchText
        );
    }

    void setSpice(Integer min, Integer max)
    {
        minSpiceLevel = min;
        maxSpiceLevel = max;
    }

    // Everything that must not be in a recipe, from tags and diets together
    static Set<DietaryTag> hiddenTags(ChefCriteriaDto criteria)
    {
        Set<DietaryTag> hidden = EnumSet.noneOf(DietaryTag.class);
        hidden.addAll(criteria.excludedTags());
        criteria.diets().forEach(diet -> hidden.addAll(diet.hiddenTags()));

        return hidden;
    }
}
