package org.yearup.models;

import jakarta.persistence.*;

import java.math.BigDecimal;

// Links a product to its ingredient. Each product belongs to one ingredient,
// but an ingredient can be sold as several products.
@Entity
@Table(name = "product_packages")
public class ProductPackage
{
    @Id
    @Column(name = "product_id")
    private int productId;

    @Column(name = "ingredient_id", nullable = false)
    private int ingredientId;

    // Usable amount in one package, in the ingredient's base unit
    @Column(name = "package_quantity", nullable = false,
            precision = 10, scale = 2)
    private BigDecimal packageQuantity;
}
