package org.jetbrains.exposed.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.sql.DriverManager

class TimeColumnTest {
    @Test
    fun generatesLocalTimesAndPreservesTimestamps() {
        val url = "jdbc:h2:mem:time_columns"
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use {
                it.execute("CREATE TABLE shifts (opens TIME NOT NULL, closes TIME, recorded TIMESTAMP NOT NULL)")
            }
            val tables = MetadataGetter({ url }).getTables().filter { it.name == "SHIFTS" }
            fun source(mappings: Map<String, String> = emptyMap()) = ExposedCodeGenerator(
                    tables, ExposedCodeGeneratorConfiguration(columnMappings = mappings), DBDialect.H2
            ).generateExposedTables().single().toString()

            assertThat(source()).contains(
                    "import java.time.LocalTime", "import org.jetbrains.exposed.sql.javatime.time",
                    "opens: Column<LocalTime> = time(\"opens\")",
                    "closes: Column<LocalTime?> = time(\"closes\").nullable()",
                    "recorded: Column<LocalDateTime> = datetime(\"recorded\")"
            )

            val mapped = source(mapOf("shifts.opens" to "time(\"start_at\")", "shifts.closes" to "time(\"end_at\")"))
            assertThat(mapped).contains(
                    "import org.jetbrains.exposed.sql.javatime.time",
                    "opens: Column<LocalTime> = time(\"start_at\")",
                    "closes: Column<LocalTime?> = time(\"end_at\").nullable()"
            )
        }
    }
}
