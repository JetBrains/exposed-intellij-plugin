package org.jetbrains.exposed.gradle

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.Test
import java.sql.DriverManager

class EnumColumnMappingTest {
    private fun generate(mapping: String, scalar: String = """float("amount")"""): String {
        val url = "jdbc:h2:mem:enumMappings${java.util.UUID.randomUUID()}"
        return DriverManager.getConnection(url, "sa", "").use { connection ->
            connection.createStatement().use {
                it.execute("CREATE TABLE orders (status OTHER, priority INT NOT NULL, label VARCHAR(32) PRIMARY KEY, amount DOUBLE)")
                it.execute("CREATE TABLE details (order_label VARCHAR(32) REFERENCES orders(label))")
            }
            val tables = MetadataGetter({ url }, "sa", "").getTables().filter {
                it.name.equals("orders", true) || it.name.equals("details", true)
            }.sortedBy { it.name.equals("details", true) }
            val config = ExposedCodeGeneratorConfiguration(packageName = "sample", columnMappings = mapOf(
                    "orders.status" to mapping,
                    "orders.priority" to """enumeration<Priority>("priority", Priority::class)""",
                    "orders.label" to """enumerationByName<Label>("label", 32, Label::class)""",
                    "details.order_label" to """enumerationByName<Label>("order_label", 32, Label::class)""",
                    "orders.amount" to scalar
            ))
            ExposedCodeGenerator(tables, config, DBDialect.H2).generateExposedTables().single().toString()
        }
    }

    @Test
    fun explicitEnumTypes() {
        val code = generate("""customEnumeration<example.Status>("status", "status", { example.Status.valueOf(it.toString()) }, { it.name })""")
        assertThat(code).doesNotContain("import PrimaryKey")
        assertThat(code.replace(Regex("""\s+"""), " ")).contains("import example.Status", "status: Column<Status?>", "customEnumeration<example.Status>",
                "}).nullable()", "priority: Column<Priority>", "enumeration<Priority>",
                "label: Column<Label>", "enumerationByName<Label>", "PrimaryKey(label)", "amount: Column<Float?>",
                "orderLabel: Column<Label?>", "references(Orders.label)")
    }

    @Test
    fun percentEscapesInScalarMappings() {
        val tables = generate("""enumeration<Status>("status%", Status::class)""", """float("tax%%")""")
        assertThat(tables).contains("""enumeration<Status>("status%", Status::class)""", """float("tax%")""")
    }

    @Test
    fun invalidEnumTypes() {
        for (call in listOf("customEnumeration", "enumeration<>", "enumerationByName<Status?>",
                "enumeration<one..Status>", "enumeration<1Status>", "enumeration<class>", "enumeration<A, B>")) {
            assertThatThrownBy { generate("""$call("status")""") }
                    .isInstanceOf(UnparseableExposedCallException::class.java)
                    .hasMessageContaining(call)
        }
    }
}
