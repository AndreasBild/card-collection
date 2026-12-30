package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.CardRepository
import de.maulmann.cardcollection.repository.CollectionBucketRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager
import org.springframework.context.annotation.Import
import java.nio.file.Files
import java.nio.file.Path

@DataJpaTest
@Import(ReferenceEntityResolver::class, SecondaryCollectionImportService::class)
class SecondaryCollectionImportServiceTest {

    @Autowired
    private lateinit var entityManager: TestEntityManager

    @Autowired
    private lateinit var importService: SecondaryCollectionImportService

    @Autowired
    private lateinit var cardRepository: CardRepository

    @Autowired
    private lateinit var collectionBucketRepository: CollectionBucketRepository

    @BeforeEach
    fun setUp() {
        entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10))
        entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20))
        entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_BASEBALL, displayName = "Baseball Collection", exportFilename = "baseball.json", isWantlist = false, sortOrder = 30))
        entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_FLAWLESS, displayName = "Exquisite Flawless", exportFilename = "flawless.json", isWantlist = false, sortOrder = 40))
        entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_PANINI, displayName = "Panini Flawless", exportFilename = "panini.json", isWantlist = false, sortOrder = 50))
        entityManager.persist(Sport(name = "Basketball"))
        entityManager.persist(Sport(name = "Baseball"))
        entityManager.persist(Sport(name = "Football"))
        entityManager.flush()
    }

    @Test
    fun `splitPlayerName splits on first space and preserves suffixes`() {
        assertThat(ReferenceEntityResolver.splitPlayerName("Ken Griffey Jr.")).isEqualTo("Ken" to "Griffey Jr.")
        assertThat(ReferenceEntityResolver.splitPlayerName("Kareem Abdul-Jabbar")).isEqualTo("Kareem" to "Abdul-Jabbar")
        assertThat(ReferenceEntityResolver.splitPlayerName("Ichiro")).isEqualTo("Ichiro" to "")
    }

    @Test
    fun `importer inserts all 4 secondary buckets, handles null and empty serials, and is idempotent`(@TempDir tempDir: Path) {
        Files.writeString(
            tempDir.resolve("wantlist.json"),
            """[
              {"player":"Juwan Howard","season":"1999-00","team":"Washington Wizards","company":"Upper Deck","brand":"UD Hardcourt","theme":"Baseline Grooves","variant":"Gold","cardNumber":"59","serialNumber":null,"printRun":1,"isAutograph":false,"isPatch":false,"isRookie":false}
            ]"""
        )
        Files.writeString(
            tempDir.resolve("baseball.json"),
            """[
              {"player":"Ken Griffey Jr.","season":"2001","team":"Seattle Mariners","company":"Upper Deck","brand":"SP","theme":"Base Set","variant":"Buy Back Autograph","cardNumber":"100","serialNumber":null,"printRun":null,"isAutograph":true,"isPatch":false,"isRookie":false}
            ]"""
        )
        Files.writeString(
            tempDir.resolve("flawless.json"),
            """[
              {"player":"Julius Erving","season":"2008","team":"Philadelphia 76ers","company":"Upper Deck","brand":"Exquisite","theme":"Flawless","variant":"Autograph","cardNumber":"FLAW-JE","serialNumber":"5","printRun":25,"isAutograph":true,"isPatch":false,"isRookie":false},
              {"player":"Kobe Bryant","season":"2008","team":"Los Angeles Lakers","company":"Upper Deck","brand":"Exquisite","theme":"Flawless","variant":"Autograph","cardNumber":"FLAW-KB","serialNumber":"","printRun":null,"isAutograph":true,"isPatch":false,"isRookie":false}
            ]"""
        )
        Files.writeString(
            tempDir.resolve("panini.json"),
            """[
              {"player":"Julius Erving","season":"2012-13","team":"Philadelphia 76ers","company":"Panini","brand":"Panini Flawless","theme":"Signatures","variant":"Ruby","cardNumber":"44","serialNumber":"4","printRun":15,"isAutograph":true,"isPatch":false,"isRookie":false}
            ]"""
        )

        val firstRun = importService.importAllFromDirectory(tempDir)
        assertThat(firstRun.inserted).isEqualTo(5)
        assertThat(firstRun.skipped).isEqualTo(0)
        assertThat(firstRun.totalCards).isEqualTo(5L)
        assertThat(firstRun.countsByCollection).containsEntry("WANTLIST", 1L)
            .containsEntry("BASEBALL", 1L)
            .containsEntry("FLAWLESS", 2L)
            .containsEntry("PANINI", 1L)

        // Verify null & empty serialNumber mapped to 0, and player split round-trips
        val baseballCard = cardRepository.findAllWithDetailsByCollectionCode(CollectionBucket.CODE_BASEBALL).single()
        assertThat(baseballCard.serialNumber).isEqualTo(0)
        assertThat(baseballCard.playerNames).isEqualTo("Ken Griffey Jr.")
        assertThat(baseballCard.cardPlayers.single().player.name).isEqualTo("Ken")
        assertThat(baseballCard.cardPlayers.single().player.surname).isEqualTo("Griffey Jr.")
        assertThat(baseballCard.cardPlayers.single().player.sport?.name).isEqualTo("Baseball")

        val kobe = cardRepository.findAllWithDetailsByCollectionCode(CollectionBucket.CODE_FLAWLESS)
            .first { it.number == "FLAW-KB" }
        assertThat(kobe.serialNumber).isEqualTo(0)

        // Shared player Julius Erving reused across FLAWLESS and PANINI
        val flawlessErving = cardRepository.findAllWithDetailsByCollectionCode(CollectionBucket.CODE_FLAWLESS)
            .first { it.number == "FLAW-JE" }.cardPlayers.single().player
        val paniniErving = cardRepository.findAllWithDetailsByCollectionCode(CollectionBucket.CODE_PANINI)
            .single().cardPlayers.single().player
        assertThat(flawlessErving.id).isEqualTo(paniniErving.id)

        // Step-of-10 ID allocation verified on card_brand, card_theme, variant
        assertThat(baseballCard.brand.id % 10L).isEqualTo(0L)
        assertThat(baseballCard.theme.id % 10L).isEqualTo(0L)
        assertThat(baseballCard.variant.id % 10L).isEqualTo(0L)

        // Re-running import must be 100% idempotent
        val secondRun = importService.importAllFromDirectory(tempDir)
        assertThat(secondRun.inserted).isEqualTo(0)
        assertThat(secondRun.skipped).isEqualTo(5)
        assertThat(secondRun.totalCards).isEqualTo(5L)
        assertThat(collectionBucketRepository.findAll()).hasSize(5)
    }
}
