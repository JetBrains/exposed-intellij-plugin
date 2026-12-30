package org.jetbrains.exposed.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.sql.DriverManager

class TableExclusionTest {
    @Test
    fun excludesOnlyMatchingTablesAndPreservesScalarForeignKeys() {
        val url = "jdbc:h2:mem:exclusions"
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use {
                it.execute("CREATE SCHEMA audit")
                it.execute("CREATE TABLE audit.history (revision INT PRIMARY KEY)")
                it.execute("CREATE TABLE public.history (kept INT NOT NULL)")
                it.execute("CREATE TABLE migrations (version_no INT)")
                it.execute("CREATE TABLE migrations_log (revision INT REFERENCES audit.history(revision))")
            }
            val tables = MetadataGetter({ url }).getTables().filter {
                it.schema.name in setOf("PUBLIC", "AUDIT")
            }
            val revision = tables.single { it.name == "MIGRATIONS_LOG" }.columns.single()
            assertThat(revision.referencedColumn.parent.schema.name).isEqualTo("AUDIT")

            fun generate(config: ExposedCodeGeneratorConfiguration) =
                    ExposedCodeGenerator(tables, config, DBDialect.H2).generateExposedTables()

            val config = ExposedCodeGeneratorConfiguration(excludeTables = listOf("audit.history", "migrations"))
            val source = generate(config).single().toString()
            assertThat(source).containsOnlyOnce("object History")
                    .contains("integer(\"kept\")", "object MigrationsLog", "revision: Column<Int?>",
                            "integer(\"revision\").nullable()")
                    .doesNotContain("object Migrations ", ".references(", "version_no")

            val separate = ExposedCodeGenerator(
                    tables, "src/test/resources/config/excludeTables.yml", DBDialect.H2
            ).generateExposedTables()
            assertThat(separate).hasSize(2)
            assertThat(separate.joinToString()).doesNotContain(".references(", "version_no")

            val defaults = ExposedCodeGenerator(tables.filter { it.name == "MIGRATIONS" })
            assertThat(defaults.generateExposedTables().single().toString()).contains("object Migrations ")
            assertThat(generate(config.copy(excludeTables = listOf("history"))).single().toString())
                    .doesNotContain("object History").contains("version_no")
        }
    }
}
