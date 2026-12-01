package com.rustor.server.fdroid

import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FdroidIndexTest {
    @Test
    fun `reads package name and metadata from verified bytes`() {
        val bytes = """
            {
              "repo": {},
              "packages": {
                "org.example.clock": {
                  "metadata": {
                    "name": {"ru": "Часы", "en-US": "Clock"},
                    "icon": {"en-US": {"name": "/icons/clock.png"}},
                    "screenshots": {"phone": {
                      "ru": [{"name": "/clock/b 2.png"}, {"name": "/clock/a.png"}],
                      "en": [{"name": "/clock/en.png"}]
                    }}
                  },
                  "versions": {
                    "old": {"file": {"name": "/clock1.apk"}, "manifest": {"versionCode": 1}},
                    "new": {"file": {"name": "/clock2.apk"}, "manifest": {"versionCode": 2}},
                    "zip": {"file": {"name": "/other.zip"}, "manifest": {"versionCode": 3}}
                  }
                }
              }
            }
        """.trimIndent().encodeToByteArray()

        val descriptor = IndexFileDescriptor(
            name = "/index-v2.json",
            size = bytes.size.toLong(),
            sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),
        )

        val index = bytes.inputStream().use { readVerifiedIndex(it, descriptor) }
        val metadata = index.packages.getValue("org.example.clock").metadata

        assertEquals("Часы", selectLocalizedText(metadata.name))
        val assets = index.packages.getValue("org.example.clock").assets()
        assertEquals("https://f-droid.org/repo/icons/clock.png", assets.iconUrl)
        assertEquals(listOf("$REPOSITORY_URL/clock/b%202.png", "$REPOSITORY_URL/clock/a.png"), assets.screenshots)
        assertEquals("$REPOSITORY_URL/clock2.apk", assets.apkUrl)
    }

    @Test
    fun `rejects unverified bytes before attempting JSON parsing`() {
        val bytes = "not JSON".encodeToByteArray()
        val descriptor = IndexFileDescriptor(
            name = "/index-v2.json",
            size = bytes.size.toLong(),
            sha256 = "00".repeat(32),
        )

        val error = assertFailsWith<IllegalArgumentException> {
            bytes.inputStream().use { readVerifiedIndex(it, descriptor) }
        }

        assertEquals("Index SHA-256 does not match the repository entry", error.message)
    }
}
