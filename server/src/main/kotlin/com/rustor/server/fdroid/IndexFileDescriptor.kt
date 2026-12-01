package com.rustor.server.fdroid

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat
import java.util.jar.JarFile

private const val FDROID_CERTIFICATE_SHA256 =
    "43238D512C1E5EB2D6569F4A3AFBF5523418B82E0A3ED1552770ABB9A9C9CCAB"

private const val ENTRY_NAME = "entry.json"
private const val MAX_ENTRY_BYTES = 1024 * 1024

private val entryJson = Json { ignoreUnknownKeys = true }

@Serializable
internal data class IndexFileDescriptor(val name: String, val size: Long, val sha256: String)

@Serializable
private data class RepositoryEntry(val index: IndexFileDescriptor)

internal fun readVerifiedIndexDescriptor(archive: Path): IndexFileDescriptor {
    val bytes = JarFile(archive.toFile(), true).use { jar ->
        val entry = requireNotNull(
            jar.entries().asSequence().singleOrNull { it.name == ENTRY_NAME },
        ) { "Expected exactly one $ENTRY_NAME in the repository archive" }

        val contents = jar.getInputStream(entry).use { it.readNBytes(MAX_ENTRY_BYTES + 1) }
        require(contents.size <= MAX_ENTRY_BYTES) { "$ENTRY_NAME exceeds the size limit" }

        val trustedSigner = entry.codeSigners.orEmpty().any { signer ->
            val certificate = signer.signerCertPath.certificates.first()
            val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            HexFormat.of().formatHex(digest).equals(FDROID_CERTIFICATE_SHA256, ignoreCase = true)
        }
        if (!trustedSigner) {
            throw SecurityException("$ENTRY_NAME has no signature from the trusted F-Droid certificate")
        }

        contents
    }

    val descriptor = entryJson.decodeFromString<RepositoryEntry>(bytes.decodeToString()).index
    require(descriptor.name == "/index-v2.json") { "Unexpected index path: ${descriptor.name}" }
    require(descriptor.size > 0) { "Invalid index size: ${descriptor.size}" }
    require(Regex("[0-9a-fA-F]{64}").matches(descriptor.sha256)) { "Invalid index SHA-256" }
    return descriptor
}
