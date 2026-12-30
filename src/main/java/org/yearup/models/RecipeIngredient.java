package org.yearup.models;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "recipe_ingredients")
public class RecipeIngredient
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recipe_ingredient_id")
    private int recipeIngredientId;

    @Column(name = "recipe_id", nullable = false)
    private int recipeId;

    @Column(name = "ingredient_id", nullable = false)
    private int ingredientId;

    // What the cook reads ("3 tbsp"). Never used in calculations.
    @Column(name = "display_quantity", nullable = false,
            precision = 10, scale = 2)
    private BigDecimal displayQuantity;

    @Column(name = "display_unit", nullable = false, length = 20)
    private String displayUnit;

    // The same amount in the ingredient's base unit. Used in calculations.
    @Column(name = "required_quantity", nullable = false,
            precision = 10, scale = 2)
    private BigDecimal requiredQuantity;

    @Column(name = "preparation", length = 100)
    private String preparation;

    @Column(name = "is_optional", nullable = false)
    private boolean optional;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
