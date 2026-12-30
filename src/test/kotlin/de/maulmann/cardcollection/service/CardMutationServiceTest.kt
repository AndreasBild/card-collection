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
}
