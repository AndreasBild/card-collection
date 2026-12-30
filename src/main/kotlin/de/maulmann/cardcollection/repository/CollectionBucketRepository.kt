package de.maulmann.cardcollection.repository

import de.maulmann.cardcollection.model.CollectionBucket
import org.springframework.data.jpa.repository.JpaRepository

interface CollectionBucketRepository : JpaRepository<CollectionBucket, Long> {
    fun findAllByOrderBySortOrderAscIdAsc(): List<CollectionBucket>
    fun findByCode(code: String): CollectionBucket?
    fun findByExportFilename(exportFilename: String): CollectionBucket?
}
