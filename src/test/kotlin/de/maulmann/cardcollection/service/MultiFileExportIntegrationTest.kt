package de.maulmann.cardcollection.service

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import de.maulmann.cardcollection.dto.CardJsonDto
import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.CardRepository
import de.maulmann.cardcollection.repository.CollectionBucketRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.io.File

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MultiFileExportIntegrationTest {

    @Autowired
    private lateinit var entityManager: TestEntityManager

    @Autowired
    private lateinit var cardRepository: CardRepository

    @Autowired
    private lateinit var collectionBucketRepository: CollectionBucketRepository

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    private lateinit var tx: TransactionTemplate
    private val mapper = jacksonObjectMapper()

    @BeforeEach
    fun setUp() {
        tx = TransactionTemplate(transactionManager)
        tx.executeWithoutResult {
            val juwanBucket = entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10))
            val wantlistBucket = entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20))
            val baseballBucket = entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_BASEBALL, displayName = "Baseball Collection", exportFilename = "baseball.json", isWantlist = false, sortOrder = 30))
            val flawlessBucket = entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_FLAWLESS, displayName = "Exquisite Flawless", exportFilename = "flawless.json", isWantlist = false, sortOrder = 40))
            val paniniBucket = entityManager.persist(CollectionBucket(code = CollectionBucket.CODE_PANINI, displayName = "Panini Flawless", exportFilename = "panini.json", isWantlist = false, sortOrder = 50))

            val bball = entityManager.persist(Sport(name = "Basketball"))
            val bsb = entityManager.persist(Sport(name = "Baseball"))
            val ud = entityManager.persist(CardManufacturer(name = "Upper Deck"))
            val panini = entityManager.persist(CardManufacturer(name = "Panini"))

            fun addCard(
                bucket: CollectionBucket,
                season: String,
                mfg: CardManufacturer,
                brand: String,
                theme: String,
                variant: String,
                number: String,
                serial: Int,
                firstName: String,
                surname: String,
                sport: Sport,
                teamName: String
            ) {
                val card = entityManager.persist(
                    Card(
                        serialNumber = serial,
                        season = entityManager.persist(Season(name = season)),
                        number = number,
                        rookieCard = false,
                        gameUsedMaterial = false,
                        autograph = true,
                        manufacturer = mfg,
                        brand = entityManager.persist(CardBrand(name = brand)),
                        variant = entityManager.persist(Variant(name = variant)),
                        theme = entityManager.persist(CardTheme(name = theme)),
                        collection = bucket
                    )
                )
                val player = entityManager.persist(Player(name = firstName, surname = surname, sport = sport))
                val team = entityManager.persist(Team(name = teamName))
                entityManager.persist(CardPlayer(CardPlayerId(card.id, player.id), card, player, team))
            }

            addCard(juwanBucket, "1994-95", ud, "Collectors Choice", "Base Set", "Base", "278", 0, "Juwan", "Howard", bball, "Washington Bullets")
            addCard(wantlistBucket, "1999-00", ud, "SPx", "Base Set", "Spectrum", "88", 1, "Juwan", "Howard", bball, "Washington Wizards")
            addCard(baseballBucket, "2001", ud, "SP", "Base Set", "Buy Back Autograph", "100", 0, "Ken", "Griffey Jr.", bsb, "Seattle Mariners")
            addCard(flawlessBucket, "2008", ud, "Exquisite", "Flawless", "Autograph", "FLAW-KB", 0, "Kobe", "Bryant", bball, "Los Angeles Lakers")
            addCard(paniniBucket, "2012-13", panini, "Panini Flawless", "Signatures", "Ruby", "2", 12, "Roy", "Hibbert", bball, "Indiana Pacers")
            entityManager.flush()
            entityManager.clear()
        }
    }

    @AfterEach
    fun cleanUp() {
        tx.executeWithoutResult {
            listOf(
                "CardPlayer", "Card", "CollectionBucket", "Grading", "Player", "Team", "Sport",
                "Season", "CardManufacturer", "CardBrand", "CardTheme", "Variant"
            ).forEach { entityManager.entityManager.createQuery("delete from $it").executeUpdate() }
        }
    }

    @Test
    fun `syncAllCollectionsToStaticSite writes all 5 isolated JSON files with expected slugs and null zero serials`(@TempDir tempDir: File) {
        val service = CardExportService(
            cardRepository = cardRepository,
            collectionBucketRepository = collectionBucketRepository,
            syncPath = File(tempDir, "cards.json").absolutePath
        )

        val results = service.syncAllCollectionsToStaticSite(tempDir)
        assertThat(results.map { it.filename })
            .containsExactly("cards.json", "wantlist.json", "baseball.json", "flawless.json", "panini.json")
        assertThat(results.sumOf { it.cardCount }).isEqualTo(5)

        fun readDtos(name: String): List<CardJsonDto> =
            mapper.readValue(File(tempDir, name), object : TypeReference<List<CardJsonDto>>() {})

        val juwan = readDtos("cards.json").single()
        assertThat(juwan.id).isEqualTo("1994-95-collectors-choice-278")
        assertThat(juwan.serialNumber).isNull()

        val wantlist = readDtos("wantlist.json").single()
        assertThat(wantlist.id).isEqualTo("1999-00-spx-spectrum-88-sn1")
        assertThat(wantlist.serialNumber).isEqualTo("1")

        val baseball = readDtos("baseball.json").single()
        assertThat(baseball.id).isEqualTo("2001-sp-base-ken-griffey-jr-100")
        assertThat(baseball.serialNumber).isNull()

        val flawless = readDtos("flawless.json").single()
        assertThat(flawless.id).isEqualTo("2008-exquisite-flawless-kobe-bryant-flaw-kb")
        assertThat(flawless.serialNumber).isNull()

        val panini = readDtos("panini.json").single()
        assertThat(panini.id).isEqualTo("2012-13-panini-flawless-signatures-roy-hibbert-2-sn12")
        assertThat(panini.serialNumber).isEqualTo("12")
    }
}
