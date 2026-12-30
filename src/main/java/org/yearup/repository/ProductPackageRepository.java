package org.yearup.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.yearup.models.ProductPackage;
import org.yearup.repository.projection.ProductOffer;

import java.util.Collection;
import java.util.List;

@Repository
public interface ProductPackageRepository
        extends JpaRepository<ProductPackage, Integer>
{
    boolean existsByProductId(int productId);

    // Loads the products of all ingredients at once instead of one by one
    @Query("""
            SELECT new org.yearup.repository.projection.ProductOffer(
                pp.ingredientId, p.productId, p.name, p.price, p.stock,
                p.imageUrl, pp.packageQuantity)
            FROM ProductPackage pp
            JOIN Product p ON p.productId = pp.productId
            WHERE pp.ingredientId IN :ingredientIds
            ORDER BY pp.ingredientId, p.productId
            """)
    List<ProductOffer> findOffersByIngredientIds(
            @Param("ingredientIds") Collection<Integer> ingredientIds);
}
