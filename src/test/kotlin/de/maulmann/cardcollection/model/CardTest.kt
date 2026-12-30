package de.maulmann.cardcollection.model

import de.maulmann.cardcollection.repository.CardRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager

@DataJpaTest
class CardTest {

    @Autowired
    private lateinit var entityManager: TestEntityManager

    @Autowired
    private lateinit var cardRepository: CardRepository

    @Test
    fun `should save and retrieve card`() {
        val manufacturer = CardManufacturer(name = "Test Manufacturer")
        entityManager.persist(manufacturer)

        val brand = CardBrand(name = "Test Brand")
        entityManager.persist(brand)

        val theme = CardTheme(name = "Test Theme")
        entityManager.persist(theme)

        val sport = Sport(name = "Test Sport")
        entityManager.persist(sport)

        val team = Team(name = "Test Team")
        entityManager.persist(team)

        val player = Player(name = "Test", surname = "Player", sport = sport)
        entityManager.persist(player)

        val season = Season(name = "2023-24")
        entityManager.persist(season)

        val variant = Variant(name = "Test Variant")
        entityManager.persist(variant)

        val grading = Grading(grade = 9.5f, gradingCompany = GradingCompany.PSA)
        entityManager.persist(grading)

        val bucket = entityManager.persist(
            CollectionBucket(code = "JUWAN_HOWARD", displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        )

        val card = Card(
            grading = grading,
            printRun = 100,
            serialNumber = 1,
            season = season,
            number = "123",
            rookieCard = true,
            gameUsedMaterial = false,
            autograph = true,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            collection = bucket
        )
        cardRepository.save(card)

        val cardPlayer = CardPlayer(
            id = CardPlayerId(card.id, player.id),
            card = card,
            player = player,
            team = team
        )
        entityManager.persist(cardPlayer)
        entityManager.flush()
        entityManager.clear()

        val foundCard = cardRepository.findById(card.id).orElse(null)
        assertThat(foundCard.id).isEqualTo(card.id)
        assertThat(foundCard.printRun).isEqualTo(100)
        assertThat(foundCard.teamNames).isEqualTo("Test Team")
        assertThat(foundCard.playerNames).isEqualTo("Test Player")
    }

    @Test
    fun `should save and retrieve card with null print run`() {
        val manufacturer = CardManufacturer(name = "Test Manufacturer 2")
        entityManager.persist(manufacturer)
        val brand = CardBrand(name = "Test Brand 2")
        entityManager.persist(brand)
        val theme = CardTheme(name = "Test Theme 2")
        entityManager.persist(theme)
        val season = Season(name = "2023-24")
        entityManager.persist(season)
        val variant = Variant(name = "Test Variant 2")
        entityManager.persist(variant)

        val bucket = entityManager.persist(
            CollectionBucket(code = "JUWAN_HOWARD", displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        )

        val card = Card(
            printRun = null,
            serialNumber = 0,
            season = season,
            number = "456",
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            collection = bucket
        )
        cardRepository.save(card)
        entityManager.flush()
        entityManager.clear()

        val foundCard = cardRepository.findById(card.id).orElse(null)
        assertThat(foundCard).isNotNull
        assertThat(foundCard.printRun).isNull()
        assertThat(foundCard.packOdds).isNull()
    }

    @Test
    fun `should save and retrieve card with pack odds`() {
        val manufacturer = CardManufacturer(name = "Test Manufacturer 3")
        entityManager.persist(manufacturer)
        val brand = CardBrand(name = "Test Brand 3")
        entityManager.persist(brand)
        val theme = CardTheme(name = "Test Theme 3")
        entityManager.persist(theme)
        val season = Season(name = "1996-97")
        entityManager.persist(season)
        val variant = Variant(name = "Refractor")
        entityManager.persist(variant)

        val bucket = entityManager.persist(
            CollectionBucket(code = "JUWAN_HOWARD", displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        )

        val card = Card(
            printRun = null,
            packOdds = "1:12",
            serialNumber = 0,
            season = season,
            number = "789",
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme,
            collection = bucket
        )
        cardRepository.save(card)
        entityManager.flush()
        entityManager.clear()

        val foundCard = cardRepository.findById(card.id).orElse(null)
        assertThat(foundCard).isNotNull
        assertThat(foundCard.packOdds).isEqualTo("1:12")
    }

    @Test
    fun `should delete orphaned grading row when grading is cleared`() {
        val bucket = entityManager.persist(
            CollectionBucket(code = "JUWAN_HOWARD", displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        )
        val grading = entityManager.persist(Grading(grade = 9.0f, gradingCompany = GradingCompany.PSA))
        val card = Card(
            grading = grading,
            serialNumber = 0,
            season = entityManager.persist(Season(name = "1995-96")),
            number = "1",
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            manufacturer = entityManager.persist(CardManufacturer(name = "Fleer")),
            brand = entityManager.persist(CardBrand(name = "Ultra")),
            variant = entityManager.persist(Variant(name = "Base")),
            theme = entityManager.persist(CardTheme(name = "Base Set")),
            collection = bucket
        )
        val saved = cardRepository.saveAndFlush(card)
        val gradingId = grading.id

        saved.grading = null
        cardRepository.saveAndFlush(saved)
        entityManager.clear()

        assertThat(entityManager.find(Grading::class.java, gradingId)).isNull()
    }
}