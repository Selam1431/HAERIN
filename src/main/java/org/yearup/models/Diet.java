package org.yearup.models;

import java.util.Set;

import static org.yearup.models.DietaryTag.*;

// The tags a diet hides. A preference, never a guarantee: see DATA_RULES.md.
public enum Diet
{
    VEGETARIAN(Set.of(MEAT, BEEF, PORK, POULTRY, FISH, SHELLFISH,
            ANIMAL_RENNET)),
    VEGAN(Set.of(MEAT, BEEF, PORK, POULTRY, FISH, SHELLFISH, ANIMAL_RENNET,
            DAIRY, EGG)),
    PESCATARIAN(Set.of(MEAT, BEEF, PORK, POULTRY, ANIMAL_RENNET));

    private final Set<DietaryTag> hiddenTags;

    Diet(Set<DietaryTag> hiddenTags)
    {
        this.hiddenTags = hiddenTags;
    }

    public Set<DietaryTag> hiddenTags()
    {
        return hiddenTags;
    }
}
