package de.maulmann.cardcollection.runner

import de.maulmann.cardcollection.service.SecondaryCollectionImportService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import java.nio.file.Paths

@Component
@Profile("import")
class SecondaryCollectionImportRunner(
    private val importService: SecondaryCollectionImportService,
    @param:Value("\${import.json.dir:../card-collectionJava/content/json}")
    private val importJsonDir: String
) : ApplicationRunner {

    private val logger = LoggerFactory.getLogger(SecondaryCollectionImportRunner::class.java)

    override fun run(args: ApplicationArguments) {
        logger.info("Running secondary collection import from {}", importJsonDir)
        val summary = importService.importAllFromDirectory(Paths.get(importJsonDir))
        logger.info(
            "IMPORT_SUMMARY inserted={} skipped={} total={} counts={}",
            summary.inserted,
            summary.skipped,
            summary.totalCards,
            summary.countsByCollection
        )
    }
}
