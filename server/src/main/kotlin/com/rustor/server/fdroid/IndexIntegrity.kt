package com.rustor.server.fdroid

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.HexFormat

internal fun verifyIndexIntegrity(
    input: InputStream,
    expectedSize: Long,
    expectedSha256: String,
    copyTo: OutputStream? = null,
) {
    require(expectedSize > 0) { "Index size must be positive: $expectedSize" }

    val digest = MessageDigest.getInstance("SHA-256")
    val expectedHash = HexFormat.of().parseHex(expectedSha256)
    require(expectedHash.size == digest.digestLength) {
        "Expected a SHA-256 digest of ${digest.digestLength} bytes"
    }

    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var totalBytes = 0L
    var bytesRead = input.read(buffer)

    while (bytesRead != -1) {
        totalBytes += bytesRead
        require(totalBytes <= expectedSize) {
            "Index exceeds the declared size of $expectedSize bytes"
        }
        digest.update(buffer, 0, bytesRead)
        copyTo?.write(buffer, 0, bytesRead)
        bytesRead = input.read(buffer)
    }

    require(totalBytes == expectedSize) {
        "Incomplete index: expected $expectedSize bytes, received $totalBytes"
    }
    require(MessageDigest.isEqual(expectedHash, digest.digest())) {
        "Index SHA-256 does not match the repository entry"
    }
}
