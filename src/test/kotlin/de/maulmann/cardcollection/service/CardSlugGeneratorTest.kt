package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.*
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CardSlugGeneratorTest {

    private fun card(
        id: Long,
        theme: String = "Base Set",
        variant: String = "Base",
        number: String = "1",
        serial: Int = 0
    ) = Card(
        id = id,
        season = Season(id = 1L, name = "1994-95"),
        number = number,
        serialNumber = serial,
        rookieCard = false,
        gameUsedMaterial = false,
        autograph = false,
        manufacturer = CardManufacturer(id = 1L, name = "Fleer"),
        brand = CardBrand(id = 1L, name = "Ultra"),
        variant = Variant(id = 1L, name = variant),
        theme = CardTheme(id = 1L, name = theme)
    )

    @Test
    fun `default theme and variant are omitted`() {
        val slug = CardSlugGenerator.generateUnique(card(1L), mutableSetOf())
        assertThat(slug).isEqualTo("1994-95-ultra-1")
    }

    @Test
    fun `non default theme variant and serial number are included`() {
        val slug = CardSlugGenerator.generateUnique(
            card(1L, theme = "Silver Prizm", variant = "Gold /10", number = "101", serial = 7),
            mutableSetOf()
        )
        assertThat(slug).isEqualTo("1994-95-ultra-silver-prizm-gold-10-101-sn7")
    }

    @Test
    fun `collisions append card id then index`() {
        val existing = mutableSetOf<String>()
        val first = CardSlugGenerator.generateUnique(card(10L), existing)
        val second = CardSlugGenerator.generateUnique(card(11L), existing)
        existing.add("$first-card11")
        val third = CardSlugGenerator.generateUnique(card(11L), existing)

        assertThat(first).isEqualTo("1994-95-ultra-1")
        assertThat(second).isEqualTo("1994-95-ultra-1-card11")
        assertThat(third).isEqualTo("1994-95-ultra-1-card11-2")
    }

    @Test
    fun `toSlug transliterates diacritics and collapses separators`() {
        assertThat(CardSlugGenerator.toSlug("  Dončić -- Ünïcode / Test  ")).isEqualTo("doncic-unicode-test")
    }

    @Test
    fun `multi-player collections include player name, normalize Base Set to base, and omit variant`() {
        val sportBball = Sport(id = 1L, name = "Basketball")
        val sportBsb = Sport(id = 2L, name = "Baseball")

        val griffeyCard = Card(
            id = 100L,
            season = Season(id = 1L, name = "2001"),
            number = "100",
            serialNumber = 0,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = true,
            manufacturer = CardManufacturer(id = 1L, name = "Upper Deck"),
            brand = CardBrand(id = 1L, name = "SP"),
            variant = Variant(id = 1L, name = "Buy Back Autograph"),
            theme = CardTheme(id = 1L, name = "Base Set"),
            collection = CollectionBucket(id = 3L, code = CollectionBucket.CODE_BASEBALL, displayName = "Baseball", exportFilename = "baseball.json")
        ).also {
            val player = Player(id = 1L, name = "Ken", surname = "Griffey Jr.", sport = sportBsb)
            it.cardPlayers.add(CardPlayer(CardPlayerId(it.id, player.id), it, player, Team(id = 1L, name = "Seattle Mariners")))
        }

        val flawlessUnnumbered = Card(
            id = 101L,
            season = Season(id = 2L, name = "2008"),
            number = "FLAW-KB",
            serialNumber = 0,
            rookieCard = false,
            gameUsedMaterial = false,
            autograph = true,
            manufacturer = CardManufacturer(id = 1L, name = "Upper Deck"),
            brand = CardBrand(id = 2L, name = "Exquisite"),
            variant = Variant(id = 2L, name = "Autograph"),
            theme = CardTheme(id = 2L, name = "Flawless"),
            collection = CollectionBucket(id = 4L, code = CollectionBucket.CODE_FLAWLESS, displayName = "Exquisite Flawless", exportFilename = "flawless.json")
        ).also {
            val player = Player(id = 2L, name = "Kobe", surname = "Bryant", sport = sportBball)
            it.cardPlayers.add(CardPlayer(CardPlayerId(it.id, player.id), it, player, Team(id = 2L, name = "Los Angeles Lakers")))
        }

        val paniniCard = Card(
            id = 102L,
            season = Season(id = 3L, name = "2012-13"),
            number = "23",
            serialNumber = 1,
            rookieCard = false,
            gameUsedMaterial = true,
            autograph = true,
            manufacturer = CardManufacturer(id = 2L, name = "Panini"),
            brand = CardBrand(id = 3L, name = "Panini Flawless"),
            variant = Variant(id = 3L, name = "Ruby"),
            theme = CardTheme(id = 3L, name = "Greats Patches Autographs"),
            collection = CollectionBucket(id = 5L, code = CollectionBucket.CODE_PANINI, displayName = "Panini Flawless", exportFilename = "panini.json")
        ).also {
            val player = Player(id = 3L, name = "James", surname = "Worthy", sport = sportBball)
            it.cardPlayers.add(CardPlayer(CardPlayerId(it.id, player.id), it, player, Team(id = 2L, name = "Los Angeles Lakers")))
        }

        assertThat(CardSlugGenerator.generateUnique(griffeyCard, mutableSetOf()))
            .isEqualTo("2001-sp-base-ken-griffey-jr-100")
        assertThat(CardSlugGenerator.generateUnique(flawlessUnnumbered, mutableSetOf()))
            .isEqualTo("2008-exquisite-flawless-kobe-bryant-flaw-kb")
        assertThat(CardSlugGenerator.generateUnique(paniniCard, mutableSetOf()))
            .isEqualTo("2012-13-panini-flawless-greats-patches-autographs-james-worthy-23-sn1")
    }
}
