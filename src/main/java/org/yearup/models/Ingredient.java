package org.yearup.models;

import jakarta.persistence.*;

// What a recipe calls for, independent of any brand or package
@Entity
@Table(name = "ingredients")
public class Ingredient
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ingredient_id")
    private int ingredientId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    // G, ML or EACH: the one unit used in every calculation
    @Column(name = "base_unit", nullable = false, length = 10)
    private String baseUnit;

    // Commonly kept at home and usually not sold here. Never assume that a
    // customer has it.
    @Column(name = "is_staple", nullable = false)
    private boolean staple;
}
