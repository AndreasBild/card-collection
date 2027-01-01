package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.*
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Cached lookup lists (manufacturers, brands, themes, ...) that feed the filter dropdowns. */
@Service
@Transactional(readOnly = true)
class ReferenceDataService(
    private val cardRepository: CardRepository,
    private val cardBrandRepository: CardBrandRepository,
    private val cardThemeRepository: CardThemeRepository,
    private val sportRepository: SportRepository,
    private val variantRepository: VariantRepository,
    private val teamRepository: TeamRepository,
    private val seasonRepository: SeasonRepository,
    private val cardManufacturerRepository: CardManufacturerRepository,
    private val collectionBucketRepository: CollectionBucketRepository
) {

    @Cacheable("collections")
    fun getAllCollections(): List<CollectionBucket> {
        return collectionBucketRepository.findAllByOrderBySortOrderAscIdAsc()
    }

    @Cacheable("brands", key = "{#manufacturerId, #root.target.normalizeCollectionCode(#collectionCode)}")
    fun getAllBrands(manufacturerId: Long? = null, collectionCode: String? = null): List<CardBrand> {
        val normalizedCollection = normalizeCollectionCode(collectionCode)
        return if (manufacturerId != null || normalizedCollection != null) {
            cardRepository.findDistinctBrandsByFilter(manufacturerId, normalizedCollection)
        } else {
            cardBrandRepository.findAllByOrderByNameAsc()
        }
    }

    @Cacheable("themes", key = "{#manufacturerId, #brandId, #root.target.normalizeCollectionCode(#collectionCode)}")
    fun getAllThemes(
        manufacturerId: Long? = null,
        brandId: Long? = null,
        collectionCode: String? = null
    ): List<CardTheme> {
        val normalizedCollection = normalizeCollectionCode(collectionCode)
        return if (manufacturerId != null || brandId != null || normalizedCollection != null) {
            cardRepository.findDistinctThemesByFilter(manufacturerId, brandId, normalizedCollection)
        } else {
            cardThemeRepository.findAllByOrderByNameAsc()
        }
    }

    @Cacheable("sports")
    fun getAllSports(): List<Sport> {
        return sportRepository.findAllByOrderByNameAsc()
    }

    @Cacheable("seasons")
    fun getAllSeasons(): List<Season> {
        return seasonRepository.findAllByOrderByNameAsc()
    }

    @Cacheable("variants", key = "{#manufacturerId, #brandId, #themeId, #root.target.normalizeCollectionCode(#collectionCode)}")
    fun getAllVariants(
        manufacturerId: Long? = null,
        brandId: Long? = null,
        themeId: Long? = null,
        collectionCode: String? = null
    ): List<Variant> {
        val normalizedCollection = normalizeCollectionCode(collectionCode)
        return if (manufacturerId != null || brandId != null || themeId != null || normalizedCollection != null) {
            cardRepository.findDistinctVariantsByFilter(manufacturerId, brandId, themeId, normalizedCollection)
        } else {
            variantRepository.findAllByOrderByNameAsc()
        }
    }

    fun normalizeCollectionCode(collectionCode: String?): String? =
        collectionCode?.trim()?.takeIf { it.isNotEmpty() && !it.equals("ALL", ignoreCase = true) }?.uppercase()

    @Cacheable("teams")
    fun getAllTeams(): List<Team> {
        return teamRepository.findAllByOrderByNameAsc()
    }

    @Cacheable("manufacturers")
    fun getAllCardManufacturers(): List<CardManufacturer> {
        return cardManufacturerRepository.findAllByOrderByNameAsc()
    }
}
