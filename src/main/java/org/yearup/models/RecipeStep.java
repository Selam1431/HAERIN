package org.yearup.models;

import jakarta.persistence.*;

@Entity
@Table(name = "recipe_steps")
public class RecipeStep
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recipe_step_id")
    private int recipeStepId;

    @Column(name = "recipe_id", nullable = false)
    private int recipeId;

    @Column(name = "step_number", nullable = false)
    private int stepNumber;

    @Column(name = "instruction", nullable = false)
    private String instruction;

    // Null when the step has no timer
    @Column(name = "timer_seconds")
    private Integer timerSeconds;
}
