package de.maulmann.cardcollection.controller

import de.maulmann.cardcollection.dto.GradingScanDownloadSummary
import de.maulmann.cardcollection.dto.SyncStatusResponse
import de.maulmann.cardcollection.dto.SyncedFileStatus
import de.maulmann.cardcollection.model.CollectionBucket
import de.maulmann.cardcollection.service.CardExportService
import de.maulmann.cardcollection.service.GradingScanDownloadService
import de.maulmann.cardcollection.service.HtmlExportService
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/export")
class ExportController(
    private val htmlExportService: HtmlExportService,
    private val cardExportService: CardExportService,
    private val gradingScanDownloadService: GradingScanDownloadService
) {

    @RequestMapping(value = ["/grading-scans/download"], method = [RequestMethod.GET, RequestMethod.POST])
    fun downloadGradingScans(
        @RequestParam(defaultValue = "false") overwrite: Boolean
    ): ResponseEntity<GradingScanDownloadSummary> {
        val summary = gradingScanDownloadService.downloadAllGradingScans(overwrite)
        return ResponseEntity.ok(summary)
    }

    @GetMapping("/json")
    fun exportJson(
        response: HttpServletResponse,
        @RequestParam(required = false) collection: String? = null
    ) {
        val filename = if (collection.isNullOrBlank()) "cards.json" else cardExportService.resolveExportFilename(collection)
        response.contentType = "application/json;charset=UTF-8"
        response.setHeader("Content-Disposition", "attachment; filename=\"$filename\"")
        if (collection.isNullOrBlank()) {
            cardExportService.writeCardsJson(response.outputStream)
        } else {
            cardExportService.writeCollectionCardsJson(response.outputStream, collection)
        }
    }

    @RequestMapping(value = ["/json/sync"], method = [RequestMethod.GET, RequestMethod.POST])
    fun syncJsonToStaticSite(): ResponseEntity<SyncStatusResponse> {
        val results = cardExportService.syncAllCollectionsToStaticSite()
        val primary = results.firstOrNull { it.code == CollectionBucket.CODE_JUWAN_HOWARD } ?: results.firstOrNull()
        val totalCards = results.sumOf { it.cardCount }
        return ResponseEntity.ok(
            SyncStatusResponse(
                status = "success",
                syncedFile = primary?.file?.absolutePath ?: cardExportService.syncPath,
                exists = primary?.file?.exists() ?: false,
                fileSizeBytes = primary?.fileSizeBytes ?: 0L,
                cardCount = totalCards,
                files = results.map {
                    SyncedFileStatus(
                        code = it.code,
                        filename = it.filename,
                        syncedFile = it.file.absolutePath,
                        cardCount = it.cardCount,
                        fileSizeBytes = it.fileSizeBytes
                    )
                }
            )
        )
    }

    @GetMapping("/csv")
    fun exportCsv(
        response: HttpServletResponse,
        @RequestParam(required = false) collection: String? = null
    ) {
        val suffix = collection?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()?.let { "-$it" } ?: ""
        response.contentType = "text/csv;charset=UTF-8"
        response.setHeader("Content-Disposition", "attachment; filename=\"card-collection$suffix.csv\"")
        if (collection.isNullOrBlank()) {
            cardExportService.writeCardsCsv(response.outputStream)
        } else {
            cardExportService.writeCardsCsv(response.outputStream, collection)
        }
    }

    @GetMapping("/html")
    fun exportHtml(
        response: HttpServletResponse,
        @RequestParam(required = false) collection: String? = null
    ) {
        val suffix = collection?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()?.let { "_$it" } ?: ""
        response.contentType = "application/zip"
        response.setHeader("Content-Disposition", "attachment; filename=\"seasons_export$suffix.zip\"")
        if (collection.isNullOrBlank()) {
            htmlExportService.writeSeasonsZip(response.outputStream)
        } else {
            htmlExportService.writeSeasonsZip(response.outputStream, collection)
        }
    }
}
