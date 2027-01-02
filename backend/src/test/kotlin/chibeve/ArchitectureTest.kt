package chibeve

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The shape of the code, as a test: which package may import which. It reads
 * the sources rather than the bytecode — an import line is exactly the thing a
 * reviewer would object to, and it keeps this free of a dependency.
 *
 * - a domain knows no technology and no other layer;
 * - a use case knows its domain and nothing below it;
 * - the platform knows no bounded context, so a context can be removed (or
 *   added) without touching it;
 * - a class per file, so a file name is a way to find a class.
 */
class ArchitectureTest {
    private val root = File("src/main/kotlin/chibeve")
    private val sources = root.walkTopDown().filter { it.extension == "kt" }.toList()

    private val technology = listOf("io.ktor", "java.sql", "com.zaxxer", "org.bouncycastle", "org.postgresql", "kotlinx.serialization")

    @Test
    fun `a domain imports no technology, and no other layer`() {
        refuse(inPackage = ".domain.", imports = technology + listOf("chibeve.platform", ".application", ".infrastructure", ".web"))
    }

    @Test
    fun `a use case imports its domain and nothing below it`() {
        refuse(inPackage = ".application", imports = technology + listOf("chibeve.platform", ".infrastructure", ".web"))
    }

    @Test
    fun `the platform and the shared kernel know no bounded context`() {
        // read from the folders: a context added tomorrow is covered without a line here
        val contexts = root.listFiles()!!.filter { it.isDirectory }.map { "chibeve.${it.name}" } - setOf("chibeve.platform", "chibeve.shared")
        refuse(inPackage = "chibeve.platform", imports = contexts)
        refuse(inPackage = "chibeve.shared", imports = contexts + "chibeve.platform")
    }

    @Test
    fun `one class per file, named after it`() {
        val declaration =
            Regex(
                """^(?:internal |private |public )?(?:data |enum |fun |sealed |abstract |open |value )*(?:class|object|interface) (\w+)""",
                RegexOption.MULTILINE,
            )
        for (file in sources) {
            val declared = declaration.findAll(file.readText()).map { it.groupValues[1] }.toList()
            if (declared.size > 1) fail("${file.name} declares ${declared.joinToString()}")
            if (declared.size == 1) assertTrue(declared[0] == file.nameWithoutExtension, "${file.name} declares ${declared[0]}")
        }
    }

    private fun refuse(
        inPackage: String,
        imports: List<String>,
    ) {
        val offenders =
            sources.filter { packageOf(it).contains(inPackage) }.flatMap { file ->
                file
                    .readLines()
                    .filter { it.startsWith("import ") }
                    .filter { line ->
                        imports.any { forbidden ->
                            line.removePrefix("import ").let { it.startsWith(forbidden) || (forbidden.startsWith(".") && it.contains(forbidden)) }
                        }
                    }.map { "${file.path}: $it" }
            }
        assertTrue(offenders.isEmpty(), "imports that cross the layering:\n" + offenders.joinToString("\n"))
    }

    private fun packageOf(file: File) = file.useLines { lines -> lines.first { it.startsWith("package ") }.removePrefix("package ") }
}
