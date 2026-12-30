package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.*
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.mockito.kotlin.*
import org.springframework.cache.Cache
import org.springframework.cache.CacheManager
import java.util.Optional

class CardMutationServiceTest {

    private val cardRepository: CardRepository = mock()
    private val collectionBucketRepository: CollectionBucketRepository = mock()
    private val manufacturerRepository: CardManufacturerRepository = mock()
    private val brandRepository: CardBrandRepository = mock()
    private val themeRepository: CardThemeRepository = mock()
    private val variantRepository: VariantRepository = mock()
    private val seasonRepository: SeasonRepository = mock()
    private val playerRepository: PlayerRepository = mock()
    private val teamRepository: TeamRepository = mock()
    private val cacheManager: CacheManager = mock()

    private val service = CardMutationService(
        cardRepository,
        collectionBucketRepository,
        manufacturerRepository,
        brandRepository,
        themeRepository,
        variantRepository,
        seasonRepository,
        playerRepository,
        teamRepository,
        cacheManager
    )

    private fun cardIn(bucket: CollectionBucket) = Card(
        id = 42L,
        serialNumber = 1,
        season = Season(id = 1L, name = "1999-00"),
        number = "88",
        rookieCard = false,
        gameUsedMaterial = false,
        autograph = false,
        manufacturer = CardManufacturer(id = 1L, name = "Upper Deck"),
        brand = CardBrand(id = 1L, name = "SPx"),
        variant = Variant(id = 1L, name = "Spectrum"),
        theme = CardTheme(id = 1L, name = "Base Set"),
        collection = bucket
    )

    @Test
    fun `acquireFromWantlist moves WANTLIST card to JUWAN_HOWARD and evicts caches`() {
        val wantlist = CollectionBucket(id = 2L, code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20)
        val juwan = CollectionBucket(id = 1L, code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        val card = cardIn(wantlist)
        val filteredCache: Cache = mock()

        whenever(cardRepository.findWithDetailsById(42L)).thenReturn(card)
        whenever(collectionBucketRepository.findByCode(CollectionBucket.CODE_JUWAN_HOWARD)).thenReturn(juwan)
        whenever(cardRepository.saveAndFlush(card)).thenReturn(card)
        whenever(cacheManager.getCache("filteredCards")).thenReturn(filteredCache)

        val moved = service.acquireFromWantlist(42L)

        assertThat(moved.collection?.code).isEqualTo(CollectionBucket.CODE_JUWAN_HOWARD)
        verify(cardRepository).saveAndFlush(card)
        verify(filteredCache).clear()
    }

    @Test
    fun `acquireFromWantlist rejects non-wantlist card`() {
        val baseball = CollectionBucket(id = 3L, code = CollectionBucket.CODE_BASEBALL, displayName = "Baseball", exportFilename = "baseball.json", isWantlist = false, sortOrder = 30)
        whenever(cardRepository.findWithDetailsById(42L)).thenReturn(cardIn(baseball))

        assertThatThrownBy { service.acquireFromWantlist(42L) }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("not in a wantlist collection")
    }

    @Test
    fun `acquireFromWantlist throws NoSuchElementException for unknown card`() {
        whenever(cardRepository.findWithDetailsById(999L)).thenReturn(null)
        assertThatThrownBy { service.acquireFromWantlist(999L) }
            .isInstanceOf(NoSuchElementException::class.java)
    }

    @Test
    fun `createCard rejects partial grading input`() {
        val juwan = CollectionBucket(id = 1L, code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        whenever(collectionBucketRepository.findById(1L)).thenReturn(Optional.of(juwan))
        whenever(manufacturerRepository.findById(1L)).thenReturn(Optional.of(CardManufacturer(id = 1L, name = "Upper Deck")))
        whenever(brandRepository.findById(1L)).thenReturn(Optional.of(CardBrand(id = 1L, name = "SPx")))
        whenever(themeRepository.findById(1L)).thenReturn(Optional.of(CardTheme(id = 1L, name = "Base Set")))
        whenever(variantRepository.findById(1L)).thenReturn(Optional.of(Variant(id = 1L, name = "Base")))
        whenever(seasonRepository.findById(1L)).thenReturn(Optional.of(Season(id = 1L, name = "1999-00")))

        val onlyCompany = de.maulmann.cardcollection.dto.CardFormDto(
            collectionId = 1L, manufacturerId = 1L, brandId = 1L, themeId = 1L, variantId = 1L, seasonId = 1L,
            gradingCompany = "PSA", grade = null
        )
        assertThatThrownBy { service.createCard(onlyCompany) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Both grading company and grade must be provided together")

        val onlyGrade = onlyCompany.copy(gradingCompany = null, grade = 9.0f)
        assertThatThrownBy { service.createCard(onlyGrade) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Both grading company and grade must be provided together")
    }

    @Test
    fun `getCardForm picks featured player deterministically on multi-player card`() {
        val juwanBucket = CollectionBucket(id = 1L, code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
        val sport = Sport(id = 1L, name = "Basketball")
        val other = Player(id = 2L, name = "Chris", surname = "Webber", sport = sport)
        val juwan = Player(id = 1L, name = "Juwan", surname = "Howard", sport = sport)
        val card = cardIn(juwanBucket)
        card.cardPlayers.add(CardPlayer(CardPlayerId(card.id, other.id), card, other, null))
        card.cardPlayers.add(CardPlayer(CardPlayerId(card.id, juwan.id), card, juwan, null))

        whenever(cardRepository.findWithDetailsById(42L)).thenReturn(card)

        val form = service.getCardForm(42L)
        assertThat(form.playerId).isEqualTo(juwan.id)
    }
}
