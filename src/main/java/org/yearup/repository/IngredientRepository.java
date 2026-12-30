package org.yearup.repository;

import org.yearup.repository.projection.IngredientFact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.yearup.models.Ingredient;

import java.util.Collection;
import java.util.List;

@Repository
public interface IngredientRepository extends JpaRepository<Ingredient, Integer>
{
    @Query("SELECT i.ingredientId FROM Ingredient i WHERE i.ingredientId IN :ids")
    List<Integer> findExistingIds(@Param("ids") Collection<Integer> ids);

    // One row per tag, and one row for an ingredient without tags
    @Query("""
            SELECT new org.yearup.repository.projection.IngredientFact(
                i.ingredientId, i.name, i.staple, t.tag)
            FROM Ingredient i
            LEFT JOIN IngredientTag t ON t.ingredientId = i.ingredientId
            ORDER BY i.ingredientId, t.tag
            """)
    List<IngredientFact> findFacts();
}
