package de.maulmann.cardcollection.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import de.maulmann.cardcollection.dto.CardJsonDto
import de.maulmann.cardcollection.model.Card
import de.maulmann.cardcollection.model.CollectionBucket
import de.maulmann.cardcollection.model.FeaturedPlayer
import de.maulmann.cardcollection.repository.CardRepository
import de.maulmann.cardcollection.repository.CollectionBucketRepository
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.io.File
import java.io.OutputStream
import java.util.Locale

data class BucketExportResult(
    val code: String,
    val displayName: String,
    val filename: String,
    val file: File,
    val cardCount: Int,
    val fileSizeBytes: Long
)

// Not transactional on purpose: findAllWithDetails*() loads everything via fetch joins, so no DB connection
// is held while serialising, streaming to the client or writing files.
@Service
class CardExportService @Autowired constructor(
    private val cardRepository: CardRepository,
    private val collectionBucketRepository: CollectionBucketRepository? = null,
    private val objectMapper: ObjectMapper = ObjectMapper().apply {
        enable(SerializationFeature.INDENT_OUTPUT)
    },
    @param:Value("\${export.json.sync-path:../card-collectionJava/content/json/cards.json}")
    var syncPath: String = "../card-collectionJava/content/json/cards.json"
) {

    constructor(
        cardRepository: CardRepository,
        objectMapper: ObjectMapper = ObjectMapper().apply {
            enable(SerializationFeature.INDENT_OUTPUT)
        },
        syncPath: String = "../card-collectionJava/content/json/cards.json"
    ) : this(cardRepository, null, objectMapper, syncPath)

    private val exportMapper: ObjectMapper = objectMapper.copy().enable(SerializationFeature.INDENT_OUTPUT)
    private val logger = LoggerFactory.getLogger(CardExportService::class.java)

    val syncDirectory: File
        get() = File(syncPath).parentFile ?: File(".")

    fun exportAllCardsToJsonDtos(): List<CardJsonDto> {
        val juwanBucket = collectionBucketRepository?.findByCode(CollectionBucket.CODE_JUWAN_HOWARD)
        val cards = if (juwanBucket != null) {
            cardRepository.findAllWithDetailsByCollectionId(juwanBucket.id)
        } else {
            cardRepository.findAllWithDetails()
        }
        val existingSlugs = mutableSetOf<String>()
        return cards.map { mapToCardJsonDto(it, existingSlugs) }
    }

    fun exportCardsToJsonDtos(collectionCode: String): List<CardJsonDto> {
        val normalized = collectionCode.trim().uppercase(Locale.ENGLISH)
        val cards = if (normalized == "ALL") {
            cardRepository.findAllWithDetails()
        } else {
            cardRepository.findAllWithDetailsByCollectionCode(normalized)
        }
        val existingSlugs = mutableSetOf<String>()
        return cards.map { mapToCardJsonDto(it, existingSlugs) }
    }

    fun resolveExportFilename(collectionCode: String?): String {
        val normalized = collectionCode?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ENGLISH)
            ?: return File(syncPath).name
        if (normalized == "ALL") return "all-cards.json"
        val bucket = collectionBucketRepository?.findByCode(normalized)
            ?: throw NoSuchElementException("Unknown collection code: $normalized")
        return bucket.exportFilename
    }

    fun mapToCardJsonDto(card: Card, existingSlugs: MutableSet<String> = mutableSetOf()): CardJsonDto {
        val people = card.peopleSummary()
        val playerStr = people.playerNames.ifBlank { null }
        val seasonStr = card.season.name.ifBlank { null }
        val teamStr = people.teamNames.ifBlank { null }
        val companyStr = card.manufacturer.name.ifBlank { null }
        val brandStr = card.brand.name.ifBlank { null }
        val themeStr = card.theme.name.ifBlank { null }
        val variantStr = card.variant.name.ifBlank { null }
        val cardNumberStr = card.number.ifBlank { null }

        val serialNumStr = if (card.serialNumber != 0) card.serialNumber.toString() else null
        val printRunVal = card.printRun
        val packOddsVal = card.packOdds?.trim()?.ifBlank { null }

        val gradingCompStr = card.grading?.gradingCompany?.name
        val gradeStr = card.grading?.grade?.let { gradeVal ->
            if (gradeVal % 1.0f == 0.0f) {
                gradeVal.toInt().toString()
            } else {
                gradeVal.toString()
            }
        }
        val gradingCertNumStr = card.gradingCertNumber?.trim()?.ifBlank { null }
        val gradingUrlStr = card.verificationUrl

        val collectionStr = playerStr ?: people.sportNames.ifBlank { null } ?: FeaturedPlayer.name
        val slugId = CardSlugGenerator.generateUnique(card, existingSlugs)

        return CardJsonDto(
            id = slugId,
            player = playerStr,
            season = seasonStr,
            team = teamStr,
            company = companyStr,
            brand = brandStr,
            theme = themeStr,
            variant = variantStr,
            cardNumber = cardNumberStr,
            serialNumber = serialNumStr,
            printRun = printRunVal,
            packOdds = packOddsVal,
            gradingCompany = gradingCompStr,
            grade = gradeStr,
            gradingCertNumber = gradingCertNumStr,
            gradingUrl = gradingUrlStr,
            isAutograph = card.autograph,
            isPatch = card.gameUsedMaterial,
            isRookie = card.rookieCard,
            collection = collectionStr,
            notes = null
        )
    }

    fun writeCardsJson(outputStream: OutputStream) {
        writeCardsJson(outputStream, File(syncPath))
    }

    fun writeCollectionCardsJson(outputStream: OutputStream, collectionCode: String) {
        val normalized = collectionCode.trim().uppercase(Locale.ENGLISH)
        if (normalized == CollectionBucket.CODE_JUWAN_HOWARD) {
            writeCardsJson(outputStream, File(syncPath))
            return
        }
        if (normalized == "ALL") {
            val dtos = exportCardsToJsonDtos("ALL")
            val json = exportMapper.writeValueAsBytes(dtos)
            outputStream.write(json)
            outputStream.flush()
            return
        }
        val bucket = collectionBucketRepository?.findByCode(normalized)
            ?: throw NoSuchElementException("Unknown collection code: $normalized")
        val dtos = exportCardsToJsonDtos(bucket.code)
        val json = exportMapper.writeValueAsBytes(dtos)
        outputStream.write(json)
        outputStream.flush()
        try {
            CardsJsonFileWriter.writeAtomically(json, dtos.size, File(syncDirectory, bucket.exportFilename))
        } catch (e: Exception) {
            logger.warn("Could not sync {} to {}: {}", bucket.exportFilename, syncDirectory.absolutePath, e.message)
        }
    }

    fun writeCardsJson(outputStream: OutputStream, syncFile: File?) {
        val dtos = exportAllCardsToJsonDtos()
        // Serialise once and reuse the bytes for both the HTTP response and the sync file.
        val json = exportMapper.writeValueAsBytes(dtos)
        outputStream.write(json)
        outputStream.flush()
        syncFile?.let { file ->
            // Best-effort side effect: the HTTP response has already been written at this point.
            try {
                CardsJsonFileWriter.writeAtomically(json, dtos.size, file)
            } catch (e: Exception) {
                logger.warn("Could not sync {} to {}: {}", file.name, file.absolutePath, e.message)
            }
        }
    }

    fun syncCardsJsonToStaticSite(dtos: List<CardJsonDto>? = null): File {
        return syncCardsJsonToStaticSite(File(syncPath), dtos)
    }

    fun syncCardsJsonToStaticSite(targetFile: File, dtos: List<CardJsonDto>? = null): File {
        val resolvedDtos = dtos ?: exportAllCardsToJsonDtos()
        syncDtosToFile(resolvedDtos, targetFile)
        return targetFile
    }

    fun syncAllCollectionsToStaticSite(): List<BucketExportResult> =
        syncAllCollectionsToStaticSite(syncDirectory)

    fun syncAllCollectionsToStaticSite(targetDir: File): List<BucketExportResult> {
        val buckets = collectionBucketRepository?.findAllByOrderBySortOrderAscIdAsc().orEmpty()
        if (buckets.isEmpty()) {
            val dtos = exportAllCardsToJsonDtos()
            val primaryFile = File(targetDir, File(syncPath).name)
            syncDtosToFile(dtos, primaryFile)
            return listOf(
                BucketExportResult(
                    code = CollectionBucket.CODE_JUWAN_HOWARD,
                    displayName = "Juwan Howard Collection",
                    filename = primaryFile.name,
                    file = primaryFile,
                    cardCount = dtos.size,
                    fileSizeBytes = primaryFile.length()
                )
            )
        }

        return buckets.map { bucket ->
            val cards = cardRepository.findAllWithDetailsByCollectionId(bucket.id)
            val existingSlugs = mutableSetOf<String>()
            val dtos = cards.map { mapToCardJsonDto(it, existingSlugs) }
            val targetFile = File(targetDir, bucket.exportFilename)
            syncDtosToFile(dtos, targetFile)
            BucketExportResult(
                code = bucket.code,
                displayName = bucket.displayName,
                filename = bucket.exportFilename,
                file = targetFile,
                cardCount = dtos.size,
                fileSizeBytes = targetFile.length()
            )
        }
    }

    private fun syncDtosToFile(dtos: List<CardJsonDto>, file: File) {
        CardsJsonFileWriter.writeAtomically(exportMapper.writeValueAsBytes(dtos), dtos.size, file)
    }

    fun writeCardsCsv(outputStream: OutputStream, collectionCode: String? = null) {
        val dtos = if (collectionCode.isNullOrBlank()) {
            exportAllCardsToJsonDtos()
        } else {
            exportCardsToJsonDtos(collectionCode)
        }
        CardCsvWriter.write(dtos, outputStream)
    }
}
