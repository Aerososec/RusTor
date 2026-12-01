package com.rustor.server.fdroid

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SignedRepositoryEntryTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `accepts the descriptor signed by the official repository`() {
        val archive = copyFixture()

        val descriptor = readVerifiedIndexDescriptor(archive)

        assertEquals("/index-v2.json", descriptor.name)
        assertTrue(descriptor.size > 0)
        assertTrue(Regex("[0-9a-fA-F]{64}").matches(descriptor.sha256))
    }

    @Test
    fun `rejects the same descriptor when its signature is removed`() {
        val signed = copyFixture()
        val unsigned = directory.resolve("unsigned.jar")
        val contents = JarFile(signed.toFile()).use { jar ->
            jar.getInputStream(jar.getJarEntry("entry.json")).use { it.readAllBytes() }
        }
        JarOutputStream(Files.newOutputStream(unsigned)).use { jar ->
            jar.putNextEntry(JarEntry("entry.json"))
            jar.write(contents)
            jar.closeEntry()
        }

        assertFailsWith<SecurityException> { readVerifiedIndexDescriptor(unsigned) }
    }

    private fun copyFixture(): Path {
        val target = directory.resolve("entry.jar")
        val resource = requireNotNull(javaClass.getResourceAsStream("/fdroid/entry.jar")) {
            "Missing test fixture: /fdroid/entry.jar"
        }
        resource.use { Files.copy(it, target) }
        return target
    }
}
