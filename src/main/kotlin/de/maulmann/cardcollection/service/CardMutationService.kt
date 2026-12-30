package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.dto.CardFormDto
import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.*
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.springframework.cache.CacheManager
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class CardMutationService(
    private val cardRepository: CardRepository,
    private val collectionBucketRepository: CollectionBucketRepository,
    private val manufacturerRepository: CardManufacturerRepository,
    private val brandRepository: CardBrandRepository,
    private val themeRepository: CardThemeRepository,
    private val variantRepository: VariantRepository,
    private val seasonRepository: SeasonRepository,
    private val playerRepository: PlayerRepository,
    private val teamRepository: TeamRepository,
    private val cacheManager: CacheManager
) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    @Transactional(readOnly = true)
    fun getCardForm(cardId: Long): CardFormDto {
        val card = cardRepository.findWithDetailsById(cardId)
            ?: throw NoSuchElementException("Card not found with id=$cardId")
        val primaryCardPlayer = card.primaryCardPlayer()
        return CardFormDto(
            id = card.id,
            collectionId = card.collection?.id,
            manufacturerId = card.manufacturer.id,
            brandId = card.brand.id,
            themeId = card.theme.id,
            variantId = card.variant.id,
            seasonId = card.season.id,
            playerId = primaryCardPlayer?.player?.id,
            teamId = primaryCardPlayer?.team?.id,
            number = card.number,
            serialNumber = card.serialNumber,
            printRun = card.printRun,
            packOdds = card.packOdds,
            rookieCard = card.rookieCard,
            gameUsedMaterial = card.gameUsedMaterial,
            autograph = card.autograph,
            gradingCompany = card.grading?.gradingCompany?.name,
            grade = card.grading?.grade,
            gradingCertNumber = card.gradingCertNumber
        )
    }

    fun createCard(form: CardFormDto): Card {
        val collection = requireCollection(form.collectionId)
        val manufacturer = requireEntity(manufacturerRepository.findById(requireNotNull(form.manufacturerId)), "Manufacturer", form.manufacturerId)
        val brand = requireEntity(brandRepository.findById(requireNotNull(form.brandId)), "Brand", form.brandId)
        val theme = requireEntity(themeRepository.findById(requireNotNull(form.themeId)), "Theme", form.themeId)
        val variant = requireEntity(variantRepository.findById(requireNotNull(form.variantId)), "Variant", form.variantId)
        val season = requireEntity(seasonRepository.findById(requireNotNull(form.seasonId)), "Season", form.seasonId)

        val card = Card(
            grading = buildGrading(form.gradingCompany, form.grade),
            gradingCertNumber = form.gradingCertNumber?.trim()?.takeIf { it.isNotEmpty() },
            printRun = form.printRun,
            packOdds = form.packOdds?.trim()?.takeIf { it.isNotEmpty() },
            serialNumber = form.serialNumber.coerceAtLeast(0),
            season = season,
            number = form.number.trim(),
            rookieCard = form.rookieCard,
            gameUsedMaterial = form.gameUsedMaterial,
            autograph = form.autograph,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            collection = collection
        )

        val saved = cardRepository.saveAndFlush(card)
        updatePrimaryPlayer(saved, form.playerId, form.teamId)
        evictCardCaches()
        return saved
    }

    fun updateCard(cardId: Long, form: CardFormDto): Card {
        val card = cardRepository.findWithDetailsById(cardId)
            ?: throw NoSuchElementException("Card not found with id=$cardId")

        card.collection = requireCollection(form.collectionId)
        card.manufacturer = requireEntity(manufacturerRepository.findById(requireNotNull(form.manufacturerId)), "Manufacturer", form.manufacturerId)
        card.brand = requireEntity(brandRepository.findById(requireNotNull(form.brandId)), "Brand", form.brandId)
        card.theme = requireEntity(themeRepository.findById(requireNotNull(form.themeId)), "Theme", form.themeId)
        card.variant = requireEntity(variantRepository.findById(requireNotNull(form.variantId)), "Variant", form.variantId)
        card.season = requireEntity(seasonRepository.findById(requireNotNull(form.seasonId)), "Season", form.seasonId)
        card.number = form.number.trim()
        card.serialNumber = form.serialNumber.coerceAtLeast(0)
        card.printRun = form.printRun
        card.packOdds = form.packOdds?.trim()?.takeIf { it.isNotEmpty() }
        card.rookieCard = form.rookieCard
        card.gameUsedMaterial = form.gameUsedMaterial
        card.autograph = form.autograph
        card.gradingCertNumber = form.gradingCertNumber?.trim()?.takeIf { it.isNotEmpty() }

        val newGrading = buildGrading(form.gradingCompany, form.grade)
        if (newGrading == null) {
            card.grading = null
        } else if (card.grading != null) {
            card.grading?.gradingCompany = newGrading.gradingCompany
            card.grading?.grade = newGrading.grade
        } else {
            card.grading = newGrading
        }

        updatePrimaryPlayer(card, form.playerId, form.teamId)
        val saved = cardRepository.saveAndFlush(card)
        evictCardCaches()
        return saved
    }

    fun acquireFromWantlist(cardId: Long): Card {
        val card = cardRepository.findWithDetailsById(cardId)
            ?: throw NoSuchElementException("Card not found with id=$cardId")

        if (card.collection?.isWantlist != true) {
            throw IllegalStateException(
                "Card id=$cardId is in collection '${card.collection?.code}', not in a wantlist collection"
            )
        }

        val targetBucket = collectionBucketRepository.findByCode(CollectionBucket.CODE_JUWAN_HOWARD)
            ?: throw IllegalStateException("Target collection '${CollectionBucket.CODE_JUWAN_HOWARD}' not found")

        card.collection = targetBucket
        val saved = cardRepository.saveAndFlush(card)
        evictCardCaches()
        return saved
    }

    private fun updatePrimaryPlayer(card: Card, playerId: Long?, teamId: Long?) {
        if (playerId == null) return
        val player = requireEntity(playerRepository.findById(playerId), "Player", playerId)
        val team = teamId?.let { requireEntity(teamRepository.findById(it), "Team", it) }

        val existing = card.cardPlayers.firstOrNull { it.id.playerId == player.id }
        if (existing != null) {
            existing.team = team
        } else {
            if (card.cardPlayers.size == 1) {
                card.cardPlayers.clear()
                entityManager.flush()
            }
            val cp = CardPlayer(
                id = CardPlayerId(cardId = card.id, playerId = player.id),
                card = card,
                player = player,
                team = team
            )
            card.cardPlayers.add(cp)
        }
    }

    private fun buildGrading(companyRaw: String?, grade: Float?): Grading? {
        val companyName = companyRaw?.trim()?.takeIf { it.isNotEmpty() }
        if (companyName == null && grade == null) return null
        if (companyName == null || grade == null) {
            throw IllegalArgumentException("Both grading company and grade must be provided together")
        }
        require(grade in 6.0f..10.0f) { "Grade must be between 6.0 and 10.0" }
        val company = GradingCompany.entries.firstOrNull { it.name.equals(companyName, ignoreCase = true) }
            ?: throw IllegalArgumentException("Unsupported grading company: $companyName")
        return Grading(grade = grade, gradingCompany = company)
    }

    private fun requireCollection(collectionId: Long?): CollectionBucket {
        val id = requireNotNull(collectionId) { "Collection is required" }
        return requireEntity(collectionBucketRepository.findById(id), "CollectionBucket", id)
    }

    private fun <T> requireEntity(opt: java.util.Optional<T>, label: String, id: Long?): T =
        opt.orElseThrow { NoSuchElementException("$label not found with id=$id") }

    private fun evictCardCaches() {
        for (name in MUTATION_EVICTED_CACHES) {
            cacheManager.getCache(name)?.clear()
        }
    }

    companion object {
        private val MUTATION_EVICTED_CACHES = listOf("filteredCards", "brands", "themes", "variants", "collections")
    }
}
