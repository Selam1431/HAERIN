package org.yearup.models;

import jakarta.persistence.*;

// Exactly one of recipeId, productId and countryId is set (enforced by the schema).
@Entity
@Table(name = "media_assets")
public class MediaAsset
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "media_asset_id")
    private int mediaAssetId;

    @Column(name = "recipe_id")
    private Integer recipeId;

    @Column(name = "product_id")
    private Integer productId;

    @Column(name = "country_id")
    private Integer countryId;

    @Column(name = "kind", nullable = false, length = 20)
    private String kind;

    @Column(name = "role", nullable = false, length = 20)
    private String role;

    // PLANNED reserves a slot for a file that does not exist yet.
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "url", nullable = false, length = 500)
    private String url;

    @Column(name = "poster_url", length = 500)
    private String posterUrl;

    @Column(name = "alt_text", nullable = false, length = 300)
    private String altText;

    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    @Column(name = "author", length = 200)
    private String author;

    @Column(name = "license", length = 100)
    private String license;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
