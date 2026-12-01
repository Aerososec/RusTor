package com.rustor.server.fdroid

import kotlin.test.Test
import kotlin.test.assertFailsWith

class IndexIntegrityTest {
    private val original = "abc".encodeToByteArray()
    private val originalSize = original.size.toLong()
    private val originalSha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun `accepts exact bytes described by the entry`() {
        original.inputStream().use { input ->
            verifyIndexIntegrity(input, originalSize, originalSha256)
        }
    }

    @Test
    fun `rejects different bytes of the same size`() {
        "abd".byteInputStream().use { input ->
            assertFailsWith<IllegalArgumentException> {
                verifyIndexIntegrity(input, originalSize, originalSha256)
            }
        }
    }

    @Test
    fun `rejects a truncated index`() {
        original.inputStream().use { input ->
            assertFailsWith<IllegalArgumentException> {
                verifyIndexIntegrity(input, originalSize + 1, originalSha256)
            }
        }
    }

    @Test
    fun `rejects an index larger than declared`() {
        original.inputStream().use { input ->
            assertFailsWith<IllegalArgumentException> {
                verifyIndexIntegrity(input, originalSize - 1, originalSha256)
            }
        }
    }
}
