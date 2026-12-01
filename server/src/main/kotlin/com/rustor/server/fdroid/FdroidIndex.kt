package com.rustor.server.fdroid

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream
import java.nio.file.Files

@Serializable
internal data class FdroidIndex(val packages: Map<String, Package>) {
    @Serializable
    data class Package(val metadata: FdroidMetadata, val versions: Map<String, Version> = emptyMap())

    @Serializable
    data class File(val name: String)

    @Serializable
    data class Version(val file: File, val manifest: Manifest)

    @Serializable
    data class Manifest(val versionCode: Long)
}

private val indexJson = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalSerializationApi::class)
internal fun readVerifiedIndex(input: InputStream, descriptor: IndexFileDescriptor): FdroidIndex {
    val temporaryFile = Files.createTempFile("rustor-fdroid-index-", ".json")
    try {
        Files.newOutputStream(temporaryFile).buffered().use { output ->
            verifyIndexIntegrity(input, descriptor.size, descriptor.sha256, output)
        }

        return Files.newInputStream(temporaryFile).use { verified ->
            indexJson.decodeFromStream<FdroidIndex>(verified)
        }
    } finally {
        Files.deleteIfExists(temporaryFile)
    }
}
