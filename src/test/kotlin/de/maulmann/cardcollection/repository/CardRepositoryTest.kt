package de.maulmann.cardcollection.repository

import de.maulmann.cardcollection.model.*
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager

@DataJpaTest
class CardRepositoryTest {

    @Autowired
    private lateinit var entityManager: TestEntityManager

    @Autowired
    private lateinit var cardRepository: CardRepository

    private lateinit var pan: CardManufacturer
    private lateinit var ud: CardManufacturer
    private lateinit var prizm: CardBrand
    private lateinit var spx: CardBrand
    private lateinit var baseTheme: CardTheme
    private lateinit var silverTheme: CardTheme
    private lateinit var baseVar: Variant
    private lateinit var goldVar: Variant
    private lateinit var season23: Season
    private lateinit var season24: Season
    private lateinit var bball: Sport
    private lateinit var player1: Player
    private lateinit var player2: Player
    private lateinit var teamHeat: Team
    private lateinit var teamLakers: Team
    private lateinit var juwanBucket: CollectionBucket
    private lateinit var wantlistBucket: CollectionBucket

    @BeforeEach
    fun setUp() {
        juwanBucket = entityManager.persist(
            CollectionBucket(code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        )
        wantlistBucket = entityManager.persist(
            CollectionBucket(code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20)
        )
        pan = entityManager.persist(CardManufacturer(name = "Panini"))
        ud = entityManager.persist(CardManufacturer(name = "Upper Deck"))
        prizm = entityManager.persist(CardBrand(name = "Prizm"))
        spx = entityManager.persist(CardBrand(name = "SPx"))
        baseTheme = entityManager.persist(CardTheme(name = "Base Set"))
        silverTheme = entityManager.persist(CardTheme(name = "Silver Prizm"))
        baseVar = entityManager.persist(Variant(name = "Base"))
        goldVar = entityManager.persist(Variant(name = "Gold /10"))
        season23 = entityManager.persist(Season(name = "2023-24"))
        season24 = entityManager.persist(Season(name = "2024-25"))
        bball = entityManager.persist(Sport(name = "Basketball"))
        player1 = entityManager.persist(Player(name = "Juwan", surname = "Howard", sport = bball))
        player2 = entityManager.persist(Player(name = "LeBron", surname = "James", sport = bball))
        teamHeat = entityManager.persist(Team(name = "Miami Heat"))
        teamLakers = entityManager.persist(Team(name = "Los Angeles Lakers"))

        val card1 = Card(
            printRun = 10,
            serialNumber = 1,
            season = season23,
            number = "101",
            rookieCard = false,
            gameUsedMaterial = true,
            autograph = true,
            manufacturer = pan,
            brand = prizm,
            variant = goldVar,
            theme = silverTheme,
            collection = juwanBucket
        )
        entityManager.persist(card1)
        entityManager.persist(CardPlayer(id = CardPlayerId(card1.id, player1.id), card = card1, player = player1, team = teamHeat))

        val card2 = Card(
            printRun = 1,
            serialNumber = 1,
            season = season24,
            number = "1",
            rookieCard = true,
            gameUsedMaterial = false,
            autograph = false,
            manufacturer = ud,
            brand = spx,
            variant = baseVar,
            theme = baseTheme,
            collection = wantlistBucket
        )
        entityManager.persist(card2)
        entityManager.persist(CardPlayer(id = CardPlayerId(card2.id, player2.id), card = card2, player = player2, team = teamLakers))

        entityManager.flush()
        entityManager.clear()
    }

    @Test
    fun `test findDistinctBrandsByManufacturerId`() {
        val brandsPan = cardRepository.findDistinctBrandsByManufacturerId(pan.id)
        assertThat(brandsPan).hasSize(1)
        assertThat(brandsPan[0].name).isEqualTo("Prizm")

        val allBrands = cardRepository.findDistinctBrandsByManufacturerId(null)
        assertThat(allBrands).hasSize(2)
    }

    @Test
    fun `test findDistinctThemesByManufacturerIdAndBrandId`() {
        val themes = cardRepository.findDistinctThemesByManufacturerIdAndBrandId(pan.id, prizm.id)
        assertThat(themes).hasSize(1)
        assertThat(themes[0].name).isEqualTo("Silver Prizm")

        val allThemes = cardRepository.findDistinctThemesByManufacturerIdAndBrandId(null, null)
        assertThat(allThemes).hasSize(2)
    }

    @Test
    fun `test findDistinctVariantsByFilter`() {
        val variants = cardRepository.findDistinctVariantsByFilter(pan.id, prizm.id, silverTheme.id)
        assertThat(variants).hasSize(1)
        assertThat(variants[0].name).isEqualTo("Gold /10")
    }

    @Test
    fun `test findAllWithDetails`() {
        val cards = cardRepository.findAllWithDetails()
        assertThat(cards).hasSize(2)
        assertThat(cards[0].playerNames).isNotBlank()
        assertThat(cards[0].season).isNotNull()
    }

    @Test
    fun `test findAllGradedWithDetails returns only graded cards with a certificate number`() {
        assertThat(cardRepository.findAllGradedWithDetails()).isEmpty()

        val grading = entityManager.persist(Grading(grade = 10.0f, gradingCompany = GradingCompany.PSA))
        val withCert = cardRepository.findAllWithDetails().first()
        val managed = entityManager.find(Card::class.java, withCert.id)!!
        managed.grading = grading
        managed.gradingCertNumber = "   "
        entityManager.flush()
        assertThat(cardRepository.findAllGradedWithDetails()).isEmpty()

        managed.gradingCertNumber = "12345678"
        entityManager.flush()
        entityManager.clear()
        val graded = cardRepository.findAllGradedWithDetails()
        assertThat(graded).hasSize(1)
        assertThat(graded[0].id).isEqualTo(withCert.id)
        assertThat(graded[0].playerNames).isNotBlank()
    }

    @Test
    fun `test facet queries only return reference rows that are used by cards`() {
        entityManager.persist(CardBrand(name = "Unused Brand"))
        entityManager.persist(CardTheme(name = "Unused Theme"))
        entityManager.persist(Variant(name = "Unused Variant"))
        entityManager.flush()

        assertThat(cardRepository.findDistinctBrandsByManufacturerId(null).map { it.name })
            .containsExactly("Prizm", "SPx")
        assertThat(cardRepository.findDistinctThemesByManufacturerIdAndBrandId(null, null).map { it.name })
            .containsExactly("Base Set", "Silver Prizm")
        assertThat(cardRepository.findDistinctVariantsByFilter(null, null, null).map { it.name })
            .containsExactly("Base", "Gold /10")
    }

    @Test
    fun `test collection filtered fetch queries return only requested bucket with details initialized`() {
        val juwanCards = cardRepository.findAllWithDetailsByCollectionId(juwanBucket.id)
        assertThat(juwanCards).hasSize(1)
        assertThat(juwanCards[0].number).isEqualTo("101")
        assertThat(juwanCards[0].collection?.code).isEqualTo(CollectionBucket.CODE_JUWAN_HOWARD)
        assertThat(juwanCards[0].playerNames).isEqualTo("Juwan Howard")

        val wantlistCards = cardRepository.findAllWithDetailsByCollectionCode(CollectionBucket.CODE_WANTLIST)
        assertThat(wantlistCards).hasSize(1)
        assertThat(wantlistCards[0].number).isEqualTo("1")
        assertThat(wantlistCards[0].collection?.isWantlist).isTrue()

        assertThat(cardRepository.countByCollectionCode(CollectionBucket.CODE_JUWAN_HOWARD)).isEqualTo(1L)
        assertThat(cardRepository.countByCollectionCode(CollectionBucket.CODE_WANTLIST)).isEqualTo(1L)

        val fetchedById = cardRepository.findWithDetailsById(juwanCards[0].id)
        assertThat(fetchedById).isNotNull
        assertThat(fetchedById?.collection?.code).isEqualTo(CollectionBucket.CODE_JUWAN_HOWARD)
        assertThat(fetchedById?.brand?.name).isEqualTo("Prizm")
    }

    @Test
    fun `test collection-scoped facet queries and countCardsByCollection`() {
        assertThat(cardRepository.findDistinctBrandsByFilter(null, CollectionBucket.CODE_JUWAN_HOWARD).map { it.name })
            .containsExactly("Prizm")
        assertThat(cardRepository.findDistinctBrandsByFilter(null, CollectionBucket.CODE_WANTLIST).map { it.name })
            .containsExactly("SPx")
        assertThat(cardRepository.findDistinctThemesByFilter(null, null, CollectionBucket.CODE_JUWAN_HOWARD).map { it.name })
            .containsExactly("Silver Prizm")
        assertThat(cardRepository.findDistinctVariantsByFilterAndCollection(null, null, null, CollectionBucket.CODE_WANTLIST).map { it.name })
            .containsExactly("Base")

        val counts = cardRepository.countCardsByCollection().associate { it.code to it.cardCount }
        assertThat(counts).containsExactly(
            org.assertj.core.api.Assertions.entry(CollectionBucket.CODE_JUWAN_HOWARD, 1L),
            org.assertj.core.api.Assertions.entry(CollectionBucket.CODE_WANTLIST, 1L)
        )
    }
}
