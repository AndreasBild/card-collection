package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.Card
import java.text.Normalizer
import java.util.Locale

/**
 * Deterministic slug rules for exported cards:
 * - Standard collections (`JUWAN_HOWARD`, `WANTLIST`): `[season]-[brand]-[theme]-[variant]-[number]-sn[serial]`,
 *   omitting the default theme ("Base Set") and variant ("Base").
 * - Multi-player collections (`BASEBALL`, `FLAWLESS`, `PANINI`): `[season]-[brand]-[theme or "base"]-[player]-[number]-sn[serial]`,
 *   omitting `variant` so downstream `market-data-cache.json` keys stay linked.
 * Collisions get `-card<id>`, then `-card<id>-<index>`.
 */
object CardSlugGenerator {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALPHANUMERIC_REGEX = Regex("[^a-z0-9]+")
    private val CONSECUTIVE_DASHES_REGEX = Regex("-+")

    fun generateUnique(
        card: Card,
        existingSlugs: MutableSet<String>,
        includePlayerInSlug: Boolean = card.collection?.usesPlayerSlugConvention == true
    ): String {
        val rawParts = mutableListOf<String>()

        card.season.name.takeIf { it.isNotBlank() }?.let { rawParts.add(it) }
        card.brand.name.takeIf { it.isNotBlank() }?.let { rawParts.add(it) }

        if (includePlayerInSlug) {
            val themePart = if (card.theme.name.isBlank() || card.theme.name.equals("Base Set", ignoreCase = true)) {
                "base"
            } else {
                card.theme.name
            }
            rawParts.add(themePart)
            card.playerNames.takeIf { it.isNotBlank() }?.let { rawParts.add(it) }
        } else {
            card.theme.name.takeIf { it.isNotBlank() && !it.equals("Base Set", ignoreCase = true) }?.let {
                rawParts.add(it)
            }
            card.variant.name.takeIf { it.isNotBlank() && !it.equals("Base", ignoreCase = true) }?.let {
                rawParts.add(it)
            }
        }

        card.number.takeIf { it.isNotBlank() }?.let { rawParts.add(it) }

        if (card.serialNumber != 0) {
            rawParts.add("sn${card.serialNumber}")
        }

        val baseSlug = rawParts.joinToString("-") { toSlug(it) }.ifBlank { "card" }

        var candidateSlug = baseSlug
        if (existingSlugs.contains(candidateSlug)) {
            candidateSlug = "$baseSlug-card${card.id}"
        }
        var index = 2
        while (existingSlugs.contains(candidateSlug)) {
            candidateSlug = "$baseSlug-card${card.id}-$index"
            index++
        }

        existingSlugs.add(candidateSlug)
        return candidateSlug
    }

    fun toSlug(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        val ascii = DIACRITICS_REGEX.replace(normalized, "")
        return NON_ALPHANUMERIC_REGEX.replace(ascii.lowercase(Locale.ENGLISH), "-")
            .replace(CONSECUTIVE_DASHES_REGEX, "-")
            .trim('-')
    }
}
