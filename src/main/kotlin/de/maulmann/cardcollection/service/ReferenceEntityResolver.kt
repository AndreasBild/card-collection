package de.maulmann.cardcollection.service

import de.maulmann.cardcollection.model.*
import de.maulmann.cardcollection.repository.*
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Finds or creates normalized reference entities for card imports.
 *
 * `card_brand`, `card_theme`, and `variant` do NOT have AUTO_INCREMENT in MySQL, so new rows are inserted
 * with an explicit step-of-10 ID (`((MAX(id) / 10) + 1) * 10`) via native SQL, which works identically on
 * both MySQL and H2.
 */
@Service
@Transactional
class ReferenceEntityResolver(
    private val manufacturerRepository: CardManufacturerRepository,
    private val brandRepository: CardBrandRepository,
    private val themeRepository: CardThemeRepository,
    private val variantRepository: VariantRepository,
    private val seasonRepository: SeasonRepository,
    private val teamRepository: TeamRepository,
    private val sportRepository: SportRepository,
    private val playerRepository: PlayerRepository
) {
    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findOrCreateManufacturer(name: String): CardManufacturer {
        val trimmed = name.trim()
        return manufacturerRepository.findByNameIgnoreCase(trimmed)
            ?: manufacturerRepository.save(CardManufacturer(name = trimmed))
    }

    fun findOrCreateBrand(name: String): CardBrand {
        val trimmed = name.trim()
        return brandRepository.findByNameIgnoreCase(trimmed)
            ?: insertWithAllocatedId("card_brand", trimmed, CardBrand::class.java)
    }

    fun findOrCreateTheme(name: String): CardTheme {
        val trimmed = name.trim()
        return themeRepository.findByNameIgnoreCase(trimmed)
            ?: insertWithAllocatedId("card_theme", trimmed, CardTheme::class.java)
    }

    fun findOrCreateVariant(name: String): Variant {
        val trimmed = name.trim()
        return variantRepository.findByNameIgnoreCase(trimmed)
            ?: insertWithAllocatedId("variant", trimmed, Variant::class.java)
    }

    fun findOrCreateSeason(name: String): Season {
        val trimmed = name.trim()
        return seasonRepository.findByNameIgnoreCase(trimmed)
            ?: seasonRepository.save(Season(name = trimmed))
    }

    fun findOrCreateTeam(name: String): Team {
        val trimmed = name.trim()
        return teamRepository.findByNameIgnoreCase(trimmed)
            ?: teamRepository.save(Team(name = trimmed))
    }

    fun findOrCreateSport(name: String): Sport {
        val trimmed = name.trim()
        return sportRepository.findByNameIgnoreCase(trimmed)
            ?: sportRepository.save(Sport(name = trimmed))
    }

    fun findOrCreatePlayer(fullName: String, sport: Sport): Player {
        val (firstName, surname) = splitPlayerName(fullName)
        return playerRepository.findByNameIgnoreCaseAndSurnameIgnoreCaseAndSportId(firstName, surname, sport.id)
            ?: playerRepository.save(Player(name = firstName, surname = surname, sport = sport))
    }

    private fun <T : Any> insertWithAllocatedId(tableName: String, name: String, entityClass: Class<T>): T {
        entityManager.flush()
        val maxId = (entityManager.createNativeQuery("SELECT COALESCE(MAX(id), 0) FROM $tableName")
            .singleResult as Number).toLong()
        val nextId = ((maxId / 10L) + 1L) * 10L
        entityManager.createNativeQuery("INSERT INTO $tableName (id, name) VALUES (:id, :name)")
            .setParameter("id", nextId)
            .setParameter("name", name)
            .executeUpdate()
        return requireNotNull(entityManager.find(entityClass, nextId)) {
            "Failed to load newly inserted $tableName row with id=$nextId"
        }
    }

    companion object {
        fun splitPlayerName(fullName: String): Pair<String, String> {
            val trimmed = fullName.trim()
            val idx = trimmed.indexOf(' ')
            return if (idx < 0) trimmed to "" else trimmed.substring(0, idx) to trimmed.substring(idx + 1).trim()
        }
    }
}
