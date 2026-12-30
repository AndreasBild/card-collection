package de.maulmann.cardcollection.service

import com.fasterxml.jackson.databind.ObjectMapper
import de.maulmann.cardcollection.dto.CardJsonDto
import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.CardRepository
import de.maulmann.cardcollection.repository.CollectionBucketRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@ExtendWith(MockitoExtension::class)
class CardExportServiceTest {

    @Mock
    private lateinit var cardRepository: CardRepository

    @Mock
    private lateinit var collectionBucketRepository: CollectionBucketRepository

    private lateinit var cardExportService: CardExportService

    @BeforeEach
    fun setUp() {
        cardExportService = CardExportService(cardRepository, collectionBucketRepository)
    }

    @Test
    fun `test mapToCardJsonDto maps all fields correctly`() {
        val season = Season(id = 1L, name = "1997-98")
        val manufacturer = CardManufacturer(id = 1L, name = "Fleer")
        val brand = CardBrand(id = 1L, name = "Fleer Metal Universe")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Precious Metal Gems Red")
        val sport = Sport(id = 1L, name = "Basketball")
        val team = Team(id = 1L, name = "Washington Bullets")
        val player = Player(id = 1L, name = "Juwan", surname = "Howard", sport = sport)

        val grading = Grading(id = 1L, grade = 9.0f, gradingCompany = GradingCompany.PSA)

        val cardRef = Card(
            id = 1L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "33",
            serialNumber = 47,
            printRun = 100,
            rookieCard = true,
            gameUsedMaterial = true,
            autograph = true,
            grading = grading,
            gradingCertNumber = "83921049"
        )

        val cardPlayer = CardPlayer(
            id = CardPlayerId(1L, player.id),
            card = cardRef,
            player = player,
            team = team
        )

        val card = Card(
            id = 1L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "33",
            serialNumber = 47,
            printRun = 100,
            packOdds = "1:288",
            rookieCard = true,
            gameUsedMaterial = true,
            autograph = true,
            grading = grading,
            gradingCertNumber = "83921049",
            cardPlayers = mutableSetOf(cardPlayer)
        )

        val dto = cardExportService.mapToCardJsonDto(card)

        assertEquals("1997-98-fleer-metal-universe-precious-metal-gems-red-33-sn47", dto.id)
        assertEquals("Juwan Howard", dto.player)
        assertEquals("1997-98", dto.season)
        assertEquals("Washington Bullets", dto.team)
        assertEquals("Fleer", dto.company)
        assertEquals("Fleer Metal Universe", dto.brand)
        assertEquals("Base Set", dto.theme)
        assertEquals("Precious Metal Gems Red", dto.variant)
        assertEquals("33", dto.cardNumber)
        assertEquals("47", dto.serialNumber)
        assertEquals(100, dto.printRun)
        assertEquals("1:288", dto.packOdds)
        assertEquals("PSA", dto.gradingCompany)
        assertEquals("9", dto.grade)
        assertEquals("83921049", dto.gradingCertNumber)
        assertEquals("https://www.psacard.com/cert/83921049", dto.gradingUrl)
        assertTrue(dto.isAutograph)
        assertTrue(dto.isPatch)
        assertTrue(dto.isRookie)
        assertEquals("Juwan Howard", dto.collection)
        assertNull(dto.notes)
    }

    @Test
    fun `test mapToCardJsonDto handles null printRun and serialNumber zero as null`() {
        val season = Season(id = 1L, name = "1994-95")
        val manufacturer = CardManufacturer(id = 1L, name = "Upper Deck")
        val brand = CardBrand(id = 1L, name = "Collectors Choice")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Base")
        val sport = Sport(id = 1L, name = "Basketball")
        val player = Player(id = 1L, name = "Juwan", surname = "Howard", sport = sport)

        val cardRef = Card(
            id = 2L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = 0,
            printRun = null,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            grading = null
        )

        val cardPlayer = CardPlayer(
            id = CardPlayerId(2L, player.id),
            card = cardRef,
            player = player,
            team = null
        )

        val card = Card(
            id = 2L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = 0,
            printRun = null,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            grading = null,
            cardPlayers = mutableSetOf(cardPlayer)
        )

        val dto = cardExportService.mapToCardJsonDto(card)

        assertEquals("1994-95-collectors-choice-278", dto.id)
        assertNull(dto.serialNumber)
        assertNull(dto.printRun)
        assertNull(dto.packOdds)
        assertNull(dto.gradingCompany)
        assertNull(dto.grade)
        assertNull(dto.gradingCertNumber)
        assertNull(dto.gradingUrl)
        assertNull(dto.team)
        assertFalse(dto.isAutograph)
        assertFalse(dto.isPatch)
        assertFalse(dto.isRookie)
    }

    @Test
    fun `test mapToCardJsonDto handles negative serialNumber correctly`() {
        val season = Season(id = 1L, name = "1994-95")
        val manufacturer = CardManufacturer(id = 1L, name = "Upper Deck")
        val brand = CardBrand(id = 1L, name = "Collectors Choice")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Base")
        val sport = Sport(id = 1L, name = "Basketball")
        val player = Player(id = 1L, name = "Juwan", surname = "Howard", sport = sport)

        val cardRef = Card(
            id = 2L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = -4,
            printRun = null,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            grading = null
        )

        val cardPlayer = CardPlayer(
            id = CardPlayerId(2L, player.id),
            card = cardRef,
            player = player,
            team = null
        )

        val card = Card(
            id = 2L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = -4,
            printRun = null,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            grading = null,
            cardPlayers = mutableSetOf(cardPlayer)
        )

        val dto = cardExportService.mapToCardJsonDto(card)

        assertEquals("1994-95-collectors-choice-278-sn-4", dto.id)
        assertEquals("-4", dto.serialNumber)
        assertNull(dto.printRun)
    }

    @Test
    fun `test writeCardsJson produces valid JSON schema`() {
        val season = Season(id = 1L, name = "1997-98")
        val manufacturer = CardManufacturer(id = 1L, name = "Fleer")
        val brand = CardBrand(id = 1L, name = "Fleer Metal Universe")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Precious Metal Gems Red")

        val card = Card(
            id = 1L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "33",
            serialNumber = 47,
            printRun = 100,
            rookieCard = false,
            gameUsedMaterial = true,
            autograph = true,
            grading = null
        )

        `when`(cardRepository.findAllWithDetails()).thenReturn(listOf(card))

        val baos = ByteArrayOutputStream()
        cardExportService.writeCardsJson(baos, null)

        val jsonString = baos.toString("UTF-8")
        assertTrue(jsonString.contains("\"id\" : \"1997-98-fleer-metal-universe-precious-metal-gems-red-33-sn47\""))
        assertTrue(jsonString.contains("\"printRun\" : 100"))
        assertTrue(jsonString.contains("\"isAutograph\" : true"))
        assertTrue(jsonString.contains("\"isPatch\" : true"))
        assertTrue(jsonString.contains("\"isRookie\" : false"))
        assertTrue(jsonString.contains("\"serialNumber\" : \"47\""))
    }

    @Test
    fun `test writeCardsJson with automatic sync file creates both stream and file`(@TempDir tempDir: File) {
        val syncFile = File(tempDir, "content/json/cards.json")
        val season = Season(id = 1L, name = "1997-98")
        val manufacturer = CardManufacturer(id = 1L, name = "Fleer")
        val brand = CardBrand(id = 1L, name = "Fleer Metal Universe")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Precious Metal Gems Red")

        val card = Card(
            id = 1L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "33",
            serialNumber = 47,
            printRun = 100,
            rookieCard = false,
            gameUsedMaterial = true,
            autograph = true,
            grading = null
        )

        `when`(cardRepository.findAllWithDetails()).thenReturn(listOf(card))

        val baos = ByteArrayOutputStream()
        cardExportService.writeCardsJson(baos, syncFile)

        assertTrue(syncFile.exists())
        val fileContent = syncFile.readText(Charsets.UTF_8)
        assertTrue(fileContent.contains("\"id\" : \"1997-98-fleer-metal-universe-precious-metal-gems-red-33-sn47\""))

        val streamContent = baos.toString("UTF-8")
        assertTrue(streamContent.contains("\"id\" : \"1997-98-fleer-metal-universe-precious-metal-gems-red-33-sn47\""))
    }

    @Test
    fun `test syncCardsJsonToStaticSite writes to target file`(@TempDir tempDir: File) {
        val syncFile = File(tempDir, "deep/nested/cards.json")
        val season = Season(id = 1L, name = "1994-95")
        val manufacturer = CardManufacturer(id = 1L, name = "Upper Deck")
        val brand = CardBrand(id = 1L, name = "Collectors Choice")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Base")

        val card = Card(
            id = 1L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = 0,
            printRun = null,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            grading = null
        )

        `when`(cardRepository.findAllWithDetails()).thenReturn(listOf(card))

        val resultFile = cardExportService.syncCardsJsonToStaticSite(syncFile)

        assertEquals(syncFile.absolutePath, resultFile.absolutePath)
        assertTrue(resultFile.exists())
        val content = resultFile.readText(Charsets.UTF_8)
        assertTrue(content.contains("\"id\" : \"1994-95-collectors-choice-278\""))
    }

    @Test
    fun `test writeCardsCsv produces valid CSV content`() {
        val season = Season(id = 1L, name = "1994-95")
        val manufacturer = CardManufacturer(id = 1L, name = "Upper Deck")
        val brand = CardBrand(id = 1L, name = "Collectors Choice")
        val theme = CardTheme(id = 1L, name = "Base Set")
        val variant = Variant(id = 1L, name = "Base")
        val sport = Sport(id = 1L, name = "Basketball")
        val player = Player(id = 1L, name = "Juwan", surname = "Howard", sport = sport)

        val cardRef = Card(
            id = 10L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = 0,
            printRun = null,
            rookieCard = true,
            gameUsedMaterial = false,
            autograph = false,
            grading = null
        )

        val cardPlayer = CardPlayer(
            id = CardPlayerId(10L, player.id),
            card = cardRef,
            player = player,
            team = null
        )

        val card = Card(
            id = 10L,
            season = season,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            number = "278",
            serialNumber = 0,
            printRun = null,
            rookieCard = true,
            gameUsedMaterial = false,
            autograph = false,
            grading = null,
            cardPlayers = mutableSetOf(cardPlayer)
        )

        `when`(cardRepository.findAllWithDetails()).thenReturn(listOf(card))

        val baos = ByteArrayOutputStream()
        cardExportService.writeCardsCsv(baos)

        val csvString = baos.toString("UTF-8")
        assertTrue(csvString.startsWith("ID,Player,Season,Team,Company,Brand,Theme,Variant,Card Number,Serial Number,Print Run,Ratio,Grading Company,Grade,Grading Cert Number,Autograph,Patch,Rookie,Collection"))
        assertTrue(csvString.contains("1994-95-collectors-choice-278,Juwan Howard,1994-95,,Upper Deck,Collectors Choice,Base Set,Base,278,,,,,,,No,No,Yes,Juwan Howard"))
    }

    @Test
    fun `test syncAllCollectionsToStaticSite fetches all cards in a single query`(@TempDir tempDir: File) {
        val juwan = CollectionBucket(id = 1L, code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        val wantlist = CollectionBucket(id = 2L, code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20)
        val card1 = Card(
            id = 1L,
            season = Season(id = 1L, name = "1994-95"),
            manufacturer = CardManufacturer(id = 1L, name = "Upper Deck"),
            brand = CardBrand(id = 1L, name = "Collectors Choice"),
            theme = CardTheme(id = 1L, name = "Base Set"),
            variant = Variant(id = 1L, name = "Base"),
            number = "278",
            serialNumber = 0,
            rookieCard = true,
            gameUsedMaterial = false,
            autograph = false,
            collection = juwan
        )
        val card2 = Card(
            id = 2L,
            season = Season(id = 2L, name = "1999-00"),
            manufacturer = CardManufacturer(id = 1L, name = "Upper Deck"),
            brand = CardBrand(id = 2L, name = "SPx"),
            theme = CardTheme(id = 1L, name = "Base Set"),
            variant = Variant(id = 2L, name = "Spectrum"),
            number = "88",
            serialNumber = 1,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            collection = wantlist
        )

        `when`(collectionBucketRepository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(listOf(juwan, wantlist))
        `when`(cardRepository.findAllWithDetails()).thenReturn(listOf(card1, card2))

        val results = cardExportService.syncAllCollectionsToStaticSite(tempDir)

        verify(cardRepository, times(1)).findAllWithDetails()
        assertEquals(2, results.size)
        assertEquals(1, results[0].cardCount)
        assertEquals(1, results[1].cardCount)
    }
}

