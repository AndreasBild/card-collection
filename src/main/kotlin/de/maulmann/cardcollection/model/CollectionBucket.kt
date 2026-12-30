package de.maulmann.cardcollection.model

import jakarta.persistence.*

@Entity
@Table(name = "collection_bucket")
class CollectionBucket(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0,

    @Column(nullable = false, unique = true, length = 64)
    var code: String,

    @Column(name = "display_name", nullable = false, length = 128)
    var displayName: String,

    @Column(name = "export_filename", nullable = false, length = 128)
    var exportFilename: String,

    @Column(name = "is_wantlist", nullable = false)
    var isWantlist: Boolean = false,

    @Column(name = "sort_order", nullable = false)
    var sortOrder: Int = 0
) {
    val usesPlayerSlugConvention: Boolean
        get() = code in MULTI_PLAYER_SLUG_CODES

    companion object {
        const val CODE_JUWAN_HOWARD = "JUWAN_HOWARD"
        const val CODE_WANTLIST = "WANTLIST"
        const val CODE_BASEBALL = "BASEBALL"
        const val CODE_FLAWLESS = "FLAWLESS"
        const val CODE_PANINI = "PANINI"
        val MULTI_PLAYER_SLUG_CODES = setOf(CODE_BASEBALL, CODE_FLAWLESS, CODE_PANINI)
    }
}
