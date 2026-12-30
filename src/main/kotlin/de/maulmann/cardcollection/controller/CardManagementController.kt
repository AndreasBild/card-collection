package de.maulmann.cardcollection.controller

import de.maulmann.cardcollection.dto.CardFormDto
import de.maulmann.cardcollection.model.CollectionBucket
import de.maulmann.cardcollection.model.GradingCompany
import de.maulmann.cardcollection.service.CardMutationService
import de.maulmann.cardcollection.service.PlayerService
import de.maulmann.cardcollection.service.ReferenceDataService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.validation.BindingResult
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import java.util.Locale

data class AcquireCardResponse(
    val id: Long,
    val collectionCode: String,
    val collectionDisplayName: String
)

@Controller
class CardManagementController(
    private val cardMutationService: CardMutationService,
    private val referenceDataService: ReferenceDataService,
    private val playerService: PlayerService
) {

    @GetMapping("/cards/new")
    fun newCardForm(
        @RequestParam(required = false) collection: String?,
        model: Model
    ): String {
        val collections = referenceDataService.getAllCollections()
        val desiredCode = collection?.trim()?.takeIf { it.isNotEmpty() && !it.equals("ALL", ignoreCase = true) }
            ?.uppercase(Locale.ENGLISH)
            ?: CollectionBucket.CODE_JUWAN_HOWARD
        val defaultBucket = collections.find { it.code.equals(desiredCode, ignoreCase = true) }
            ?: collections.find { it.code == CollectionBucket.CODE_JUWAN_HOWARD }
            ?: collections.firstOrNull()

        model.addAttribute("cardForm", CardFormDto(collectionId = defaultBucket?.id))
        model.addAttribute("isEdit", false)
        populateFormLookups(model, collections)
        return "card-form"
    }

    @PostMapping("/cards")
    fun createCard(
        @Valid @ModelAttribute("cardForm") form: CardFormDto,
        bindingResult: BindingResult,
        model: Model,
        redirectAttributes: RedirectAttributes
    ): String {
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", false)
            populateFormLookups(model, referenceDataService.getAllCollections())
            return "card-form"
        }
        val created = cardMutationService.createCard(form)
        val bucketCode = created.collection?.code ?: CollectionBucket.CODE_JUWAN_HOWARD
        redirectAttributes.addFlashAttribute("successMessage", "Card #${created.id} created in ${created.collection?.displayName ?: bucketCode}.")
        return redirectUrlForBucket(bucketCode)
    }

    @GetMapping("/cards/{id}/edit")
    fun editCardForm(@PathVariable id: Long, model: Model): String {
        val form = cardMutationService.getCardForm(id)
        model.addAttribute("cardForm", form)
        model.addAttribute("isEdit", true)
        populateFormLookups(model, referenceDataService.getAllCollections())
        return "card-form"
    }

    @PostMapping("/cards/{id}/edit")
    fun updateCard(
        @PathVariable id: Long,
        @Valid @ModelAttribute("cardForm") form: CardFormDto,
        bindingResult: BindingResult,
        model: Model,
        redirectAttributes: RedirectAttributes
    ): String {
        form.id = id
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", true)
            populateFormLookups(model, referenceDataService.getAllCollections())
            return "card-form"
        }
        val updated = cardMutationService.updateCard(id, form)
        val bucketCode = updated.collection?.code ?: CollectionBucket.CODE_JUWAN_HOWARD
        redirectAttributes.addFlashAttribute("successMessage", "Card #${updated.id} updated.")
        return redirectUrlForBucket(bucketCode)
    }

    @PostMapping("/cards/{id}/acquire")
    fun acquireCard(
        @PathVariable id: Long,
        redirectAttributes: RedirectAttributes
    ): String {
        return try {
            val moved = cardMutationService.acquireFromWantlist(id)
            redirectAttributes.addFlashAttribute(
                "successMessage",
                "Card #${moved.id} moved from Wantlist to ${moved.collection?.displayName ?: CollectionBucket.CODE_JUWAN_HOWARD}."
            )
            "redirect:/cards"
        } catch (e: NoSuchElementException) {
            redirectAttributes.addFlashAttribute("errorMessage", e.message ?: "Card not found.")
            "redirect:/cards?collection=${CollectionBucket.CODE_WANTLIST}"
        } catch (e: IllegalStateException) {
            redirectAttributes.addFlashAttribute("errorMessage", e.message ?: "Card cannot be acquired.")
            "redirect:/cards?collection=${CollectionBucket.CODE_WANTLIST}"
        }
    }

    @PostMapping("/api/cards/{id}/acquire")
    @ResponseBody
    fun acquireCardApi(@PathVariable id: Long): ResponseEntity<Any> {
        return try {
            val moved = cardMutationService.acquireFromWantlist(id)
            val target = moved.collection
            ResponseEntity.ok(
                AcquireCardResponse(
                    id = moved.id,
                    collectionCode = target?.code ?: CollectionBucket.CODE_JUWAN_HOWARD,
                    collectionDisplayName = target?.displayName ?: "Juwan Howard Collection"
                )
            )
        } catch (e: NoSuchElementException) {
            ResponseEntity.status(HttpStatus.NOT_FOUND).body(mapOf("error" to (e.message ?: "Card not found")))
        } catch (e: IllegalStateException) {
            ResponseEntity.status(HttpStatus.BAD_REQUEST).body(mapOf("error" to (e.message ?: "Invalid operation")))
        }
    }

    private fun populateFormLookups(model: Model, collections: List<CollectionBucket>) {
        model.addAttribute("collections", collections)
        model.addAttribute("manufacturers", referenceDataService.getAllCardManufacturers())
        model.addAttribute("brands", referenceDataService.getAllBrands())
        model.addAttribute("themes", referenceDataService.getAllThemes())
        model.addAttribute("variants", referenceDataService.getAllVariants())
        model.addAttribute("seasons", referenceDataService.getAllSeasons())
        model.addAttribute("players", playerService.getPlayers())
        model.addAttribute("teams", referenceDataService.getAllTeams())
        model.addAttribute("gradingCompanies", GradingCompany.entries)
    }

    private fun redirectUrlForBucket(code: String): String =
        if (code.equals(CollectionBucket.CODE_JUWAN_HOWARD, ignoreCase = true)) {
            "redirect:/cards"
        } else {
            "redirect:/cards?collection=$code"
        }
}
