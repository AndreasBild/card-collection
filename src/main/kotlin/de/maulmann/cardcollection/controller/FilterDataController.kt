package de.maulmann.cardcollection.controller

import de.maulmann.cardcollection.model.CardBrand
import de.maulmann.cardcollection.model.CardTheme
import de.maulmann.cardcollection.model.Variant
import de.maulmann.cardcollection.service.ReferenceDataService
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.concurrent.TimeUnit

@RestController
@RequestMapping("/api/filters")
class FilterDataController(private val referenceDataService: ReferenceDataService) {

    private val filterCacheControl = CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic()

    @GetMapping("/brands")
    fun getBrandsForFilter(
        @RequestParam(required = false) manufacturerId: Long?,
        @RequestParam(required = false) collection: String? = null
    ): ResponseEntity<List<CardBrand>> {
        val brands = if (collection.isNullOrBlank()) {
            referenceDataService.getAllBrands(manufacturerId)
        } else {
            referenceDataService.getAllBrands(manufacturerId, collection)
        }
        return ResponseEntity.ok()
            .cacheControl(filterCacheControl)
            .body(brands)
    }

    @GetMapping("/themes")
    fun getThemesForFilter(
        @RequestParam(required = false) manufacturerId: Long?,
        @RequestParam(required = false) brandId: Long?,
        @RequestParam(required = false) collection: String? = null
    ): ResponseEntity<List<CardTheme>> {
        val themes = if (collection.isNullOrBlank()) {
            referenceDataService.getAllThemes(manufacturerId = manufacturerId, brandId = brandId)
        } else {
            referenceDataService.getAllThemes(manufacturerId = manufacturerId, brandId = brandId, collectionCode = collection)
        }
        return ResponseEntity.ok()
            .cacheControl(filterCacheControl)
            .body(themes)
    }

    @GetMapping("/variants")
    fun getVariantsForFilter(
        @RequestParam(required = false) manufacturerId: Long?,
        @RequestParam(required = false) brandId: Long?,
        @RequestParam(required = false) themeId: Long?,
        @RequestParam(required = false) collection: String? = null
    ): ResponseEntity<List<Variant>> {
        val variants = if (collection.isNullOrBlank()) {
            referenceDataService.getAllVariants(manufacturerId, brandId, themeId)
        } else {
            referenceDataService.getAllVariants(manufacturerId, brandId, themeId, collection)
        }
        return ResponseEntity.ok()
            .cacheControl(filterCacheControl)
            .body(variants)
    }
}

