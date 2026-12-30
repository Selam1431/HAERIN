package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.models.dto.RecipeStepDto;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Sql("classpath:recipe-test-data.sql")
class RecipeStepRepositoryTest
{
    @Autowired
    private RecipeStepRepository recipeStepRepository;

    @Test
    void findStepsByRecipeId_shouldOrderByStepNumberAndKeepNullTimers()
    {
        assertEquals(List.of(
                new RecipeStepDto(1, "Simmer the rice", 900),
                new RecipeStepDto(2, "Brown the beef", 420),
                new RecipeStepDto(3, "Serve", null)),
                recipeStepRepository.findStepsByRecipeId(1));
    }

    @Test
    void findStepsByRecipeId_shouldReturnEmptyList_whenNoStepsExist()
    {
        assertTrue(recipeStepRepository.findStepsByRecipeId(5).isEmpty());
    }
}
