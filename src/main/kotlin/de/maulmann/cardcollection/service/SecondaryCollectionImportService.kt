package de.maulmann.cardcollection.service

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.CardRepository
import de.maulmann.cardcollection.repository.CollectionBucketRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.nio.file.Files
import java.nio.file.Path

@JsonIgnoreProperties(ignoreUnknown = true)
data class ImportCardJson(
    val id: String? = null,
    val player: String? = null,
    val season: String? = null,
    val team: String? = null,
    val company: String? = null,
    val brand: String? = null,
    val theme: String? = null,
    val variant: String? = null,
    val cardNumber: String? = null,
    val serialNumber: String? = null,
    val printRun: Int? = null,
    val packOdds: String? = null,
    val gradingCompany: String? = null,
    val grade: String? = null,
    val gradingCertNumber: String? = null,
    val isAutograph: Boolean = false,
    val isPatch: Boolean = false,
    val isRookie: Boolean = false
)

data class BucketImportSpec(
    val collectionCode: String,
    val filename: String,
    val defaultSportName: String
)

data class ImportSummary(
    val inserted: Int,
    val skipped: Int,
    val countsByCollection: Map<String, Long>,
    val totalCards: Long
)

@Service
class SecondaryCollectionImportService(
    private val collectionBucketRepository: CollectionBucketRepository,
    private val cardRepository: CardRepository,
    private val referenceEntityResolver: ReferenceEntityResolver,
    private val objectMapper: ObjectMapper = jacksonObjectMapper()
) {
    private val logger = LoggerFactory.getLogger(SecondaryCollectionImportService::class.java)

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    private data class CardNaturalKey(
        val collectionId: Long,
        val season: String,
        val company: String,
        val brand: String,
        val theme: String,
        val variant: String,
        val number: String,
        val serialNumber: Int,
        val printRun: Int?,
        val player: String,
        val team: String,
        val isAutograph: Boolean,
        val isPatch: Boolean,
        val isRookie: Boolean
    )

    @Transactional
    fun importAllFromDirectory(jsonDir: Path): ImportSummary {
        var inserted = 0
        var skipped = 0

        for (spec in SECONDARY_BUCKETS) {
            val filePath = jsonDir.resolve(spec.filename)
            require(Files.exists(filePath)) { "Import JSON file not found: $filePath" }

            val bucket = collectionBucketRepository.findByCode(spec.collectionCode)
                ?: throw IllegalStateException("CollectionBucket not found for code=${spec.collectionCode}")

            val sport = referenceEntityResolver.findOrCreateSport(spec.defaultSportName)
            val existingKeys = cardRepository.findAllWithDetailsByCollectionId(bucket.id)
                .map { toNaturalKey(it, bucket.id) }
                .toMutableSet()

            val jsonCards: List<ImportCardJson> = Files.newInputStream(filePath).use { input ->
                objectMapper.readValue(input, object : TypeReference<List<ImportCardJson>>() {})
            }

            logger.info("Importing {} card(s) from {} into {}", jsonCards.size, filePath.toAbsolutePath(), bucket.code)

            for (jsonCard in jsonCards) {
                val serialInt = parseSerialNumber(jsonCard.serialNumber)
                val playerName = jsonCard.player?.trim().orEmpty()
                val teamName = jsonCard.team?.trim().orEmpty()
                val seasonName = jsonCard.season?.trim().orEmpty()
                val companyName = jsonCard.company?.trim().orEmpty()
                val brandName = jsonCard.brand?.trim().orEmpty()
                val themeName = jsonCard.theme?.trim().orEmpty().ifEmpty { "Base Set" }
                val variantName = jsonCard.variant?.trim().orEmpty().ifEmpty { "Base" }
                val cardNumber = jsonCard.cardNumber?.trim().orEmpty()

                val key = CardNaturalKey(
                    collectionId = bucket.id,
                    season = seasonName.lowercase(),
                    company = companyName.lowercase(),
                    brand = brandName.lowercase(),
                    theme = themeName.lowercase(),
                    variant = variantName.lowercase(),
                    number = cardNumber.lowercase(),
                    serialNumber = serialInt,
                    printRun = jsonCard.printRun,
                    player = playerName.lowercase(),
                    team = teamName.lowercase(),
                    isAutograph = jsonCard.isAutograph,
                    isPatch = jsonCard.isPatch,
                    isRookie = jsonCard.isRookie
                )

                if (key in existingKeys) {
                    skipped++
                    continue
                }

                val manufacturer = referenceEntityResolver.findOrCreateManufacturer(companyName)
                val brand = referenceEntityResolver.findOrCreateBrand(brandName)
                val theme = referenceEntityResolver.findOrCreateTheme(themeName)
                val variant = referenceEntityResolver.findOrCreateVariant(variantName)
                val season = referenceEntityResolver.findOrCreateSeason(seasonName)
                val team = teamName.takeIf { it.isNotEmpty() }?.let { referenceEntityResolver.findOrCreateTeam(it) }
                val grading = buildGrading(jsonCard.gradingCompany, jsonCard.grade)

                val card = Card(
                    grading = grading,
                    gradingCertNumber = jsonCard.gradingCertNumber?.trim()?.takeIf { it.isNotEmpty() },
                    printRun = jsonCard.printRun,
                    packOdds = jsonCard.packOdds?.trim()?.takeIf { it.isNotEmpty() },
                    serialNumber = serialInt,
                    season = season,
                    number = cardNumber,
                    rookieCard = jsonCard.isRookie,
                    gameUsedMaterial = jsonCard.isPatch,
                    autograph = jsonCard.isAutograph,
                    manufacturer = manufacturer,
                    brand = brand,
                    variant = variant,
                    theme = theme,
                    collection = bucket
                )
                val savedCard = cardRepository.saveAndFlush(card)

                if (playerName.isNotEmpty()) {
                    val player = referenceEntityResolver.findOrCreatePlayer(playerName, sport)
                    val cardPlayer = CardPlayer(
                        id = CardPlayerId(cardId = savedCard.id, playerId = player.id),
                        card = savedCard,
                        player = player,
                        team = team
                    )
                    entityManager.persist(cardPlayer)
                    savedCard.cardPlayers.add(cardPlayer)
                }

                existingKeys.add(key)
                inserted++
            }
        }

        entityManager.flush()

        val countsByCollection = linkedMapOf<String, Long>()
        for (bucket in collectionBucketRepository.findAllByOrderBySortOrderAscIdAsc()) {
            countsByCollection[bucket.code] = cardRepository.countByCollectionCode(bucket.code)
        }
        val totalCards = countsByCollection.values.sum()

        logger.info(
            "Secondary collection import finished: inserted={}, skipped={}, total={}, counts={}",
            inserted, skipped, totalCards, countsByCollection
        )
        return ImportSummary(
            inserted = inserted,
            skipped = skipped,
            countsByCollection = countsByCollection,
            totalCards = totalCards
        )
    }

    private fun toNaturalKey(card: Card, collectionId: Long): CardNaturalKey {
        val people = card.peopleSummary()
        return CardNaturalKey(
            collectionId = collectionId,
            season = card.season.name.trim().lowercase(),
            company = card.manufacturer.name.trim().lowercase(),
            brand = card.brand.name.trim().lowercase(),
            theme = card.theme.name.trim().lowercase(),
            variant = card.variant.name.trim().lowercase(),
            number = card.number.trim().lowercase(),
            serialNumber = card.serialNumber,
            printRun = card.printRun,
            player = people.playerNames.trim().lowercase(),
            team = people.teamNames.trim().lowercase(),
            isAutograph = card.autograph,
            isPatch = card.gameUsedMaterial,
            isRookie = card.rookieCard
        )
    }

    private fun buildGrading(companyRaw: String?, gradeRaw: String?): Grading? {
        val companyName = companyRaw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val gradeValue = gradeRaw?.trim()?.toFloatOrNull() ?: return null
        val company = GradingCompany.entries.firstOrNull { it.name.equals(companyName, ignoreCase = true) }
            ?: return null
        return Grading(grade = gradeValue, gradingCompany = company)
    }

    companion object {
        val SECONDARY_BUCKETS = listOf(
            BucketImportSpec(CollectionBucket.CODE_WANTLIST, "wantlist.json", "Basketball"),
            BucketImportSpec(CollectionBucket.CODE_BASEBALL, "baseball.json", "Baseball"),
            BucketImportSpec(CollectionBucket.CODE_FLAWLESS, "flawless.json", "Basketball"),
            BucketImportSpec(CollectionBucket.CODE_PANINI, "panini.json", "Basketball")
        )

        fun parseSerialNumber(raw: String?): Int {
            val cleaned = raw?.trim()?.removePrefix("#")?.trim()
            return if (cleaned.isNullOrEmpty() || cleaned == "-" || cleaned == "—") 0 else cleaned.toInt()
        }
    }
}
