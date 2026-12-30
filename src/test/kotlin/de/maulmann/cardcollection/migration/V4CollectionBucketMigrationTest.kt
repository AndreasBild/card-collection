package de.maulmann.cardcollection.migration

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.sql.DriverManager

class V4CollectionBucketMigrationTest {

    @Test
    fun `V4 migration creates collection_bucket, seeds 5 buckets, backfills cards, and enforces constraints`() {
        val url = "jdbc:h2:mem:v4_migration_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        val migrationSql = Files.readString(
            java.nio.file.Path.of("src/main/resources/db/migration/V4__add_collection_buckets.sql")
        )
        // H2 MySQL mode rejects MySQL bit literals (b'0'/b'1') in DEFAULT clauses and table options;
        // real MySQL 8 executes the verbatim file.
        val h2CompatibleSql = migrationSql
            .replace("b'0'", "false")
            .replace("b'1'", "true")
            .replace("bit(1)", "boolean")
            .replace(Regex("""ENGINE=InnoDB[^;]*;"""), ";")

        DriverManager.getConnection(url, "sa", "").use { conn ->
            conn.createStatement().use { stmt ->
                stmt.execute("CREATE TABLE `season` (`id` bigint NOT NULL AUTO_INCREMENT PRIMARY KEY, `name` varchar(255) NOT NULL)")
                stmt.execute("CREATE TABLE `card` (`id` bigint NOT NULL AUTO_INCREMENT PRIMARY KEY, `season_id` bigint NOT NULL, `number` varchar(255) NOT NULL DEFAULT '')")
                stmt.execute("INSERT INTO `season` (`id`, `name`) VALUES (1, '1994-95')")
                stmt.execute("INSERT INTO `card` (`id`, `season_id`, `number`) VALUES (100, 1, '278')")
            }
        }

        val tempMigrationsDir = Files.createTempDirectory("v4-flyway-test")
        try {
            Files.writeString(tempMigrationsDir.resolve("V4__add_collection_buckets.sql"), h2CompatibleSql)
            val flyway = Flyway.configure()
                .dataSource(url, "sa", "")
                .locations("filesystem:${tempMigrationsDir.toAbsolutePath()}")
                .baselineOnMigrate(true)
                .baselineVersion("3")
                .load()
            val result = flyway.migrate()
            assertThat(result.migrationsExecuted).isEqualTo(1)
        } finally {
            Files.walk(tempMigrationsDir).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }

        DriverManager.getConnection(url, "sa", "").use { conn ->
            conn.createStatement().use { stmt ->
                val buckets = mutableListOf<String>()
                stmt.executeQuery("SELECT id, code, export_filename, is_wantlist, sort_order FROM collection_bucket ORDER BY sort_order").use { rs ->
                    while (rs.next()) {
                        buckets.add("${rs.getLong(1)}|${rs.getString(2)}|${rs.getString(3)}|${rs.getBoolean(4)}|${rs.getInt(5)}")
                    }
                }
                assertThat(buckets).containsExactly(
                    "1|JUWAN_HOWARD|cards.json|false|10",
                    "2|WANTLIST|wantlist.json|true|20",
                    "3|BASEBALL|baseball.json|false|30",
                    "4|FLAWLESS|flawless.json|false|40",
                    "5|PANINI|panini.json|false|50"
                )

                stmt.executeQuery("SELECT collection_id FROM card WHERE id = 100").use { rs ->
                    assertThat(rs.next()).isTrue()
                    assertThat(rs.getLong(1)).isEqualTo(1L)
                }

                // FK constraint must reject unknown collection_id
                assertThatThrownBy {
                    stmt.execute("INSERT INTO card (id, season_id, number, collection_id) VALUES (101, 1, '1', 999)")
                }.isInstanceOf(Exception::class.java)

                // Unique constraints on code and export_filename
                assertThatThrownBy {
                    stmt.execute("INSERT INTO collection_bucket (code, display_name, export_filename, is_wantlist, sort_order) VALUES ('PANINI', 'Dup', 'dup.json', false, 99)")
                }.isInstanceOf(Exception::class.java)
                assertThatThrownBy {
                    stmt.execute("INSERT INTO collection_bucket (code, display_name, export_filename, is_wantlist, sort_order) VALUES ('DUP', 'Dup', 'panini.json', false, 99)")
                }.isInstanceOf(Exception::class.java)
            }
        }
    }
}
