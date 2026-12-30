package org.yearup.repository;

import org.yearup.repository.projection.OwnedMedia;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.yearup.models.MediaAsset;
import org.yearup.models.dto.MediaAssetDto;

import java.util.List;

// Only READY rows may leave the API. See database/food_store/DATA_RULES.md.
@Repository
public interface MediaAssetRepository extends JpaRepository<MediaAsset, Integer>
{
    boolean existsByProductId(int productId);

    @Query("""
            SELECT new org.yearup.models.dto.MediaAssetDto(
                m.kind, m.role, m.url, m.posterUrl, m.altText,
                m.sourceUrl, m.author, m.license)
            FROM MediaAsset m
            WHERE m.countryId = :countryId AND m.status = 'READY'
            ORDER BY m.sortOrder, m.mediaAssetId
            """)
    List<MediaAssetDto> findReadyByCountryId(@Param("countryId") int countryId);

    @Query("""
            SELECT new org.yearup.models.dto.MediaAssetDto(
                m.kind, m.role, m.url, m.posterUrl, m.altText,
                m.sourceUrl, m.author, m.license)
            FROM MediaAsset m
            WHERE m.recipeId = :recipeId AND m.status = 'READY'
            ORDER BY m.sortOrder, m.mediaAssetId
            """)
    List<MediaAssetDto> findReadyByRecipeId(@Param("recipeId") int recipeId);

    // Everything one screen of recommendations needs, in one query
    @Query("""
            SELECT new org.yearup.repository.projection.OwnedMedia(
                m.recipeId, m.productId, m.countryId,
                m.kind, m.role, m.url, m.posterUrl, m.altText,
                m.sourceUrl, m.author, m.license)
            FROM MediaAsset m
            WHERE m.status = 'READY'
              AND (m.recipeId IN :recipeIds
                   OR m.productId IN :productIds
                   OR m.countryId IN :countryIds)
            ORDER BY m.sortOrder, m.mediaAssetId
            """)
    List<OwnedMedia> findReadyByOwners(
            @Param("recipeIds") Collection<Integer> recipeIds,
            @Param("productIds") Collection<Integer> productIds,
            @Param("countryIds") Collection<Integer> countryIds);
}
