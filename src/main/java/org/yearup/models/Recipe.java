package org.yearup.models;

import jakarta.persistence.*;

// Every query on this entity must filter on published.
@Entity
@Table(name = "recipes")
public class Recipe
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recipe_id")
    private int recipeId;

    @Column(name = "country_id", nullable = false)
    private int countryId;

    @Column(name = "slug", nullable = false, length = 100)
    private String slug;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "local_name", length = 100)
    private String localName;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "story")
    private String story;

    @Column(name = "servings", nullable = false)
    private int servings;

    @Column(name = "prep_minutes", nullable = false)
    private int prepMinutes;

    @Column(name = "cook_minutes", nullable = false)
    private int cookMinutes;

    // Hands-off time, such as dough rising
    @Column(name = "rest_minutes", nullable = false)
    private int restMinutes;

    @Column(name = "difficulty", nullable = false, length = 20)
    private String difficulty;

    @Column(name = "spice_level", nullable = false)
    private int spiceLevel;

    @Column(name = "is_published", nullable = false)
    private boolean published;
}
