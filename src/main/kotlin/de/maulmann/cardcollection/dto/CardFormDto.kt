package de.maulmann.cardcollection.dto

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

data class CardFormDto(
    var id: Long? = null,

    @field:NotNull(message = "Collection is required")
    var collectionId: Long? = null,

    @field:NotNull(message = "Manufacturer is required")
    var manufacturerId: Long? = null,

    @field:NotNull(message = "Brand is required")
    var brandId: Long? = null,

    @field:NotNull(message = "Theme is required")
    var themeId: Long? = null,

    @field:NotNull(message = "Variant is required")
    var variantId: Long? = null,

    @field:NotNull(message = "Season is required")
    var seasonId: Long? = null,

    var playerId: Long? = null,

    var teamId: Long? = null,

    @field:Size(max = 255, message = "Card number must be at most 255 characters")
    var number: String = "",

    @field:Min(value = 0, message = "Serial number must be 0 or greater (0 = unnumbered)")
    var serialNumber: Int = 0,

    @field:Min(value = 1, message = "Print run must be at least 1")
    var printRun: Int? = null,

    @field:Size(max = 50, message = "Pack odds must be at most 50 characters")
    var packOdds: String? = null,

    var rookieCard: Boolean = false,
    var gameUsedMaterial: Boolean = false,
    var autograph: Boolean = false,

    var gradingCompany: String? = null,

    @field:DecimalMin(value = "6.0", message = "Grade must be between 6.0 and 10.0")
    @field:DecimalMax(value = "10.0", message = "Grade must be between 6.0 and 10.0")
    var grade: Float? = null,

    @field:Size(max = 64, message = "Grading certificate number must be at most 64 characters")
    var gradingCertNumber: String? = null
) {
    @get:jakarta.validation.constraints.AssertTrue(message = "Both grading company and grade must be provided together")
    val isGradingConsistent: Boolean
        get() = (gradingCompany.isNullOrBlank() && grade == null) ||
            (!gradingCompany.isNullOrBlank() && grade != null)
}
