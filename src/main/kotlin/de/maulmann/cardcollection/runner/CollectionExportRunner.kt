package de.maulmann.cardcollection.runner

import de.maulmann.cardcollection.service.CardExportService
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component

@Component
@Profile("export")
class CollectionExportRunner(
    private val cardExportService: CardExportService
) : ApplicationRunner {

    private val logger = LoggerFactory.getLogger(CollectionExportRunner::class.java)

    override fun run(args: ApplicationArguments) {
        val results = cardExportService.syncAllCollectionsToStaticSite()
        for (result in results) {
            logger.info(
                "EXPORT_FILE code={} filename={} cards={} bytes={} path={}",
                result.code,
                result.filename,
                result.cardCount,
                result.fileSizeBytes,
                result.file.absolutePath
            )
        }
        val totalCards = results.sumOf { it.cardCount }
        logger.info("EXPORT_SUMMARY files={} totalCards={}", results.size, totalCards)
    }
}
