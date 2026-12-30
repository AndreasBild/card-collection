package de.maulmann.cardcollection.controller

import de.maulmann.cardcollection.dto.CardFormDto
import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.service.CardMutationService
import de.maulmann.cardcollection.service.PlayerService
import de.maulmann.cardcollection.service.ReferenceDataService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.servlet.view.InternalResourceViewResolver

class CardManagementControllerTest {

    private val cardMutationService: CardMutationService = mock()
    private val referenceDataService: ReferenceDataService = mock()
    private val playerService: PlayerService = mock()

    private lateinit var mockMvc: MockMvc

    private val juwan = CollectionBucket(id = 1L, code = CollectionBucket.CODE_JUWAN_HOWARD, displayName = "Juwan Howard Collection", exportFilename = "cards.json", isWantlist = false, sortOrder = 10)
    private val wantlist = CollectionBucket(id = 2L, code = CollectionBucket.CODE_WANTLIST, displayName = "Wantlist", exportFilename = "wantlist.json", isWantlist = true, sortOrder = 20)

    @BeforeEach
    fun setUp() {
        val viewResolver = InternalResourceViewResolver().apply {
            setPrefix("/templates/")
            setSuffix(".html")
        }
        mockMvc = MockMvcBuilders.standaloneSetup(
            CardManagementController(cardMutationService, referenceDataService, playerService)
        ).setViewResolvers(viewResolver).build()

        whenever(referenceDataService.getAllCollections()).thenReturn(listOf(juwan, wantlist))
    }

    @Test
    fun `GET new card form preselects requested collection`() {
        mockMvc.perform(get("/cards/new").param("collection", "WANTLIST"))
            .andExpect(status().isOk)
            .andExpect(view().name("card-form"))
            .andExpect(model().attribute("isEdit", false))
            .andExpect(model().attributeExists("collections"))
    }

    @Test
    fun `GET edit card form loads existing card`() {
        whenever(cardMutationService.getCardForm(42L)).thenReturn(
            CardFormDto(id = 42L, collectionId = 2L, manufacturerId = 1L, brandId = 1L, themeId = 1L, variantId = 1L, seasonId = 1L)
        )

        mockMvc.perform(get("/cards/42/edit"))
            .andExpect(status().isOk)
            .andExpect(view().name("card-form"))
            .andExpect(model().attribute("isEdit", true))
    }

    @Test
    fun `POST createCard creates card and redirects to target collection`() {
        val created = Card(
            id = 50L,
            serialNumber = 0,
            season = Season(id = 1L, name = "1999-00"),
            number = "88",
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = false,
            manufacturer = CardManufacturer(id = 1L, name = "Upper Deck"),
            brand = CardBrand(id = 1L, name = "SPx"),
            variant = Variant(id = 1L, name = "Spectrum"),
            theme = CardTheme(id = 1L, name = "Base Set"),
            collection = wantlist
        )
        whenever(cardMutationService.createCard(any())).thenReturn(created)

        mockMvc.perform(
            post("/cards")
                .param("collectionId", "2")
                .param("manufacturerId", "1")
                .param("brandId", "1")
                .param("themeId", "1")
                .param("variantId", "1")
                .param("seasonId", "1")
                .param("number", "88")
                .param("serialNumber", "0")
        )
            .andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/cards?collection=WANTLIST"))
            .andExpect(flash().attributeExists("successMessage"))
    }

    @Test
    fun `POST acquire card redirects to Juwan Howard collection`() {
        val moved = Card(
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
            collection = juwan
        )
        whenever(cardMutationService.acquireFromWantlist(42L)).thenReturn(moved)

        mockMvc.perform(post("/cards/42/acquire"))
            .andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/cards"))
            .andExpect(flash().attributeExists("successMessage"))

        mockMvc.perform(post("/api/cards/42/acquire"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(42))
            .andExpect(jsonPath("$.collectionCode").value("JUWAN_HOWARD"))
    }
}
