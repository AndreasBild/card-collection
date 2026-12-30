package de.maulmann.cardcollection.controller

import de.maulmann.cardcollection.dto.CardListItem
import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.service.CardService
import de.maulmann.cardcollection.service.ReferenceDataService
import de.maulmann.cardcollection.service.PlayerService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.servlet.view.InternalResourceViewResolver

@ExtendWith(MockitoExtension::class)
class CardControllerTest {

    private lateinit var mockMvc: MockMvc

    @Mock
    private lateinit var cardService: CardService

    @Mock
    private lateinit var referenceDataService: ReferenceDataService

    @Mock
    private lateinit var playerService: PlayerService

    @InjectMocks
    private lateinit var cardController: CardController

    @BeforeEach
    fun setUp() {
        val viewResolver = InternalResourceViewResolver().apply {
            setPrefix("/templates/")
            setSuffix(".html")
        }
        mockMvc = MockMvcBuilders.standaloneSetup(cardController)
            .setViewResolvers(viewResolver)
            .build()
    }

    @Test
    fun `getCards renders cards view with pagination and model attributes`() {
        val manufacturer = CardManufacturer(id = 1L, name = "Panini")
        val brand = CardBrand(id = 1L, name = "Prizm")
        val theme = CardTheme(id = 1L, name = "Base")
        val season = Season(id = 1L, name = "2023-24")
        val variant = Variant(id = 1L, name = "Base")
        val sport = Sport(id = 1L, name = "Basketball")
        val player = Player(id = 1L, name = "Juwan", surname = "Howard", sport = sport)
        val team = Team(id = 1L, name = "Miami Heat")

        val card = Card(
            id = 1L,
            printRun = 100,
            serialNumber = 1,
            season = season,
            number = "10",
            rookieCard = true,
            gameUsedMaterial = false,
            autograph = false,
            manufacturer = manufacturer,
            brand = brand,
            variant = variant,
            theme = theme
        )
        card.cardPlayers.add(CardPlayer(id = CardPlayerId(1L, 1L), card = card, player = player, team = team))

        val page = PageImpl(listOf(CardListItem.from(card)), PageRequest.of(0, 20), 1)

        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)
        whenever(referenceDataService.getAllCardManufacturers()).thenReturn(listOf(manufacturer))
        whenever(playerService.getPlayers()).thenReturn(listOf(player))
        whenever(referenceDataService.getAllBrands(collectionCode = CollectionBucket.CODE_JUWAN_HOWARD)).thenReturn(listOf(brand))
        whenever(referenceDataService.getAllThemes(collectionCode = CollectionBucket.CODE_JUWAN_HOWARD)).thenReturn(listOf(theme))
        whenever(referenceDataService.getAllSports()).thenReturn(listOf(sport))
        whenever(referenceDataService.getAllSeasons()).thenReturn(listOf(season))
        whenever(referenceDataService.getAllVariants(collectionCode = CollectionBucket.CODE_JUWAN_HOWARD)).thenReturn(listOf(variant))
        whenever(referenceDataService.getAllTeams()).thenReturn(listOf(team))

        mockMvc.perform(get("/cards"))
            .andExpect(status().isOk)
            .andExpect(view().name("cards"))
            .andExpect(model().attributeExists("cards"))
            .andExpect(model().attributeExists("cardPage"))
            .andExpect(model().attributeExists("currentPage"))
            .andExpect(model().attributeExists("totalPages"))
            .andExpect(model().attributeExists("totalItems"))
            .andExpect(model().attribute("totalItems", 1L))
            .andExpect(model().attributeExists("jsonLdSchema"))
    }

    @Test
    fun `getCards handles root path slash`() {
        val page = PageImpl(emptyList<CardListItem>(), PageRequest.of(0, 20), 0)
        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)

        mockMvc.perform(get("/"))
            .andExpect(status().isOk)
            .andExpect(view().name("cards"))
            .andExpect(model().attributeExists("jsonLdSchema"))
    }

    @Test
    fun `getCards with sorting and filtering parameters`() {
        val page = PageImpl(emptyList<CardListItem>(), PageRequest.of(0, 10), 0)
        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)

        mockMvc.perform(
            get("/cards")
                .param("page", "0")
                .param("size", "10")
                .param("sort", "number,desc")
                .param("rookieCard", "true")
        )
            .andExpect(status().isOk)
            .andExpect(view().name("cards"))
            .andExpect(model().attribute("currentSortProperty", "number"))
            .andExpect(model().attribute("currentSortDirection", "DESC"))
    }
    @Test
    fun `getCards with unsupported sort property falls back to id`() {
        val page = PageImpl(emptyList<CardListItem>(), PageRequest.of(0, 10), 0)
        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)

        mockMvc.perform(get("/cards").param("sort", "bogusField,desc"))
            .andExpect(status().isOk)
            .andExpect(model().attributeExists("error"))

        val pageableCaptor = argumentCaptor<org.springframework.data.domain.Pageable>()
        verify(cardService).getCardsFiltered(any(), pageableCaptor.capture())
        org.junit.jupiter.api.Assertions.assertNotNull(pageableCaptor.firstValue.sort.getOrderFor("id"))
        org.junit.jupiter.api.Assertions.assertNull(pageableCaptor.firstValue.sort.getOrderFor("bogusField"))
    }



    @Test
    fun `getCards with size all parameter`() {
        val page = PageImpl(emptyList<CardListItem>(), PageRequest.of(0, 100_000), 0)
        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)

        mockMvc.perform(
            get("/cards")
                .param("size", "all")
        )
            .andExpect(status().isOk)
            .andExpect(view().name("cards"))
            .andExpect(model().attribute("pageSize", "all"))
            .andExpect(model().attribute("isAllSize", true))
    }

    @Test
    fun `getCards populates activeFilterChips when filters are provided`() {
        val manufacturer = CardManufacturer(id = 5L, name = "Upper Deck")
        val page = PageImpl(emptyList<CardListItem>(), PageRequest.of(0, 20), 0)
        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)
        whenever(referenceDataService.getAllCardManufacturers()).thenReturn(listOf(manufacturer))

        val result = mockMvc.perform(
            get("/cards")
                .param("manufacturerId", "5")
                .param("rookieCard", "true")
        )
            .andExpect(status().isOk)
            .andExpect(model().attributeExists("activeFilterChips"))
            .andReturn()

        @Suppress("UNCHECKED_CAST")
        val chips = result.modelAndView?.model?.get("activeFilterChips") as List<ActiveFilterChip>
        org.junit.jupiter.api.Assertions.assertEquals(2, chips.size)
        org.junit.jupiter.api.Assertions.assertTrue(chips.any { it.label == "Manufacturer" && it.value == "Upper Deck" })
        org.junit.jupiter.api.Assertions.assertTrue(chips.any { it.label == "Rookie" && it.value == "Yes" })
    }

    @Test
    fun `getCards defaults to JUWAN_HOWARD collection and respects explicit collection filter`() {
        val wantlist = CollectionBucket(id = 2L, code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20)
        val page = PageImpl(emptyList<CardListItem>(), PageRequest.of(0, 20), 0)
        whenever(cardService.getCardsFiltered(any(), any())).thenReturn(page)
        whenever(referenceDataService.getAllCollections()).thenReturn(listOf(wantlist))

        mockMvc.perform(get("/cards"))
            .andExpect(status().isOk)
            .andExpect(model().attribute("selectedCollectionCode", CollectionBucket.CODE_JUWAN_HOWARD))

        val filterCaptor = argumentCaptor<de.maulmann.cardcollection.dto.CardFilter>()
        verify(cardService).getCardsFiltered(filterCaptor.capture(), any())
        org.junit.jupiter.api.Assertions.assertEquals(CollectionBucket.CODE_JUWAN_HOWARD, filterCaptor.firstValue.collection)

        mockMvc.perform(get("/cards").param("collection", "WANTLIST"))
            .andExpect(status().isOk)
            .andExpect(model().attribute("selectedCollectionCode", CollectionBucket.CODE_WANTLIST))
            .andExpect(model().attribute("pageTitle", "Wantlist"))
    }
}
