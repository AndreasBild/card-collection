package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.*
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class ReferenceDataServiceTest {

    private lateinit var cardRepository: CardRepository
    private lateinit var cardBrandRepository: CardBrandRepository
    private lateinit var cardThemeRepository: CardThemeRepository
    private lateinit var sportRepository: SportRepository
    private lateinit var variantRepository: VariantRepository
    private lateinit var teamRepository: TeamRepository
    private lateinit var seasonRepository: SeasonRepository
    private lateinit var cardManufacturerRepository: CardManufacturerRepository
    private lateinit var collectionBucketRepository: CollectionBucketRepository
    private lateinit var referenceDataService: ReferenceDataService

    @BeforeEach
    fun setUp() {
        cardRepository = mock<CardRepository>()
        cardBrandRepository = mock<CardBrandRepository>()
        cardThemeRepository = mock<CardThemeRepository>()
        sportRepository = mock<SportRepository>()
        variantRepository = mock<VariantRepository>()
        teamRepository = mock<TeamRepository>()
        seasonRepository = mock<SeasonRepository>()
        cardManufacturerRepository = mock<CardManufacturerRepository>()
        collectionBucketRepository = mock<CollectionBucketRepository>()

        referenceDataService = ReferenceDataService(
            cardRepository,
            cardBrandRepository,
            cardThemeRepository,
            sportRepository,
            variantRepository,
            teamRepository,
            seasonRepository,
            cardManufacturerRepository,
            collectionBucketRepository
        )
    }

    @Test
    fun `getAllBrands with and without manufacturerId`() {
        val brand = CardBrand(id = 1L, name = "Prizm")
        whenever(cardRepository.findDistinctBrandsByFilter(1L, null)).thenReturn(listOf(brand))
        whenever(cardBrandRepository.findAllByOrderByNameAsc()).thenReturn(listOf(brand))

        val filteredBrands = referenceDataService.getAllBrands(1L)
        assertThat(filteredBrands).hasSize(1)

        val allBrands = referenceDataService.getAllBrands(null)
        assertThat(allBrands).hasSize(1)
    }

    @Test
    fun `getAllThemes with and without filter parameters`() {
        val theme = CardTheme(id = 1L, name = "Base")
        whenever(cardRepository.findDistinctThemesByFilter(1L, 2L, null)).thenReturn(listOf(theme))
        whenever(cardThemeRepository.findAllByOrderByNameAsc()).thenReturn(listOf(theme))

        val filteredThemes = referenceDataService.getAllThemes(1L, 2L)
        assertThat(filteredThemes).hasSize(1)

        val allThemes = referenceDataService.getAllThemes(null, null)
        assertThat(allThemes).hasSize(1)
    }

    @Test
    fun `getAllVariants with and without filter parameters`() {
        val variant = Variant(id = 1L, name = "Gold")
        whenever(cardRepository.findDistinctVariantsByFilter(1L, 2L, 3L, null)).thenReturn(listOf(variant))
        whenever(variantRepository.findAllByOrderByNameAsc()).thenReturn(listOf(variant))

        val filteredVariants = referenceDataService.getAllVariants(1L, 2L, 3L)
        assertThat(filteredVariants).hasSize(1)

        val allVariants = referenceDataService.getAllVariants(null, null, null)
        assertThat(allVariants).hasSize(1)
    }

    @Test
    fun `normalizeCollectionCode canonicalizes case whitespace ALL and blanks`() {
        assertThat(referenceDataService.normalizeCollectionCode(null)).isNull()
        assertThat(referenceDataService.normalizeCollectionCode("")).isNull()
        assertThat(referenceDataService.normalizeCollectionCode("   ")).isNull()
        assertThat(referenceDataService.normalizeCollectionCode("ALL")).isNull()
        assertThat(referenceDataService.normalizeCollectionCode(" all ")).isNull()
        assertThat(referenceDataService.normalizeCollectionCode(" juwan_howard ")).isEqualTo("JUWAN_HOWARD")
        assertThat(referenceDataService.normalizeCollectionCode("Baseball")).isEqualTo("BASEBALL")
    }

    @Test
    fun `getAllSports getAllTeams and getAllCardManufacturers return sorted results`() {
        val sport = Sport(id = 1L, name = "Basketball")
        val team = Team(id = 1L, name = "Washington Bullets")
        val manufacturer = CardManufacturer(id = 1L, name = "Upper Deck")

        whenever(sportRepository.findAllByOrderByNameAsc()).thenReturn(listOf(sport))
        whenever(teamRepository.findAllByOrderByNameAsc()).thenReturn(listOf(team))
        whenever(cardManufacturerRepository.findAllByOrderByNameAsc()).thenReturn(listOf(manufacturer))

        assertThat(referenceDataService.getAllSports()).containsExactly(sport)
        assertThat(referenceDataService.getAllTeams()).containsExactly(team)
        assertThat(referenceDataService.getAllCardManufacturers()).containsExactly(manufacturer)
    }
}
