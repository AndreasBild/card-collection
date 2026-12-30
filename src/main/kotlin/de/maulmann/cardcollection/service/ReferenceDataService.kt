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

    @Cacheable("brands")
    fun getAllBrands(manufacturerId: Long? = null, collectionCode: String? = null): List<CardBrand> {
        val normalizedCollection = normalizeCollectionCode(collectionCode)
        return when {
            normalizedCollection != null ->
                cardRepository.findDistinctBrandsByFilter(manufacturerId, normalizedCollection)
            manufacturerId != null ->
                cardRepository.findDistinctBrandsByManufacturerId(manufacturerId)
            else ->
                cardBrandRepository.findAllByOrderByNameAsc()
        }
    }

    @Cacheable("themes")
    fun getAllThemes(
        manufacturerId: Long? = null,
        brandId: Long? = null,
        collectionCode: String? = null
    ): List<CardTheme> {
        val normalizedCollection = normalizeCollectionCode(collectionCode)
        return when {
            normalizedCollection != null ->
                cardRepository.findDistinctThemesByFilter(manufacturerId, brandId, normalizedCollection)
            manufacturerId != null || brandId != null ->
                cardRepository.findDistinctThemesByManufacturerIdAndBrandId(manufacturerId, brandId)
            else ->
                cardThemeRepository.findAllByOrderByNameAsc()
        }
    }

    @Cacheable("sports")
    fun getAllSports(): List<Sport> {
        return sportRepository.findAll()
    }

    @Cacheable("seasons")
    fun getAllSeasons(): List<Season> {
        return seasonRepository.findAllByOrderByNameAsc()
    }

    @Cacheable("variants")
    fun getAllVariants(
        manufacturerId: Long? = null,
        brandId: Long? = null,
        themeId: Long? = null,
        collectionCode: String? = null
    ): List<Variant> {
        val normalizedCollection = normalizeCollectionCode(collectionCode)
        return when {
            normalizedCollection != null ->
                cardRepository.findDistinctVariantsByFilterAndCollection(manufacturerId, brandId, themeId, normalizedCollection)
            manufacturerId != null || brandId != null || themeId != null ->
                cardRepository.findDistinctVariantsByFilter(manufacturerId, brandId, themeId)
            else ->
                variantRepository.findAll()
        }
    }

    private fun normalizeCollectionCode(collectionCode: String?): String? =
        collectionCode?.trim()?.takeIf { it.isNotEmpty() && !it.equals("ALL", ignoreCase = true) }?.uppercase()

    @Cacheable("teams")
    fun getAllTeams(): List<Team> {
        return teamRepository.findAll()
    }

    @Cacheable("manufacturers")
    fun getAllCardManufacturers(): List<CardManufacturer> {
        return cardManufacturerRepository.findAll()
    }
}
