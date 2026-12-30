package org.yearup.models;

import jakarta.persistence.*;

import java.io.Serializable;

// A preference tag. A missing tag does NOT mean allergen-free.
@Entity
@Table(name = "ingredient_tags")
@IdClass(IngredientTag.Key.class)
public class IngredientTag
{
    @Id
    @Column(name = "ingredient_id")
    private int ingredientId;

    @Id
    @Column(name = "tag", length = 20)
    private String tag;

    public record Key(int ingredientId, String tag) implements Serializable
    {
    }
}
