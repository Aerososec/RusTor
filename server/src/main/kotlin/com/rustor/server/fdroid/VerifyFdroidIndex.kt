package com.rustor.server.fdroid

import com.rustor.server.catalog.CatalogDto
import com.rustor.server.catalog.publishCatalog
import com.rustor.server.catalog.requiredCategories
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path

internal const val REPOSITORY_URL = "https://f-droid.org/repo"
private const val MAX_ARCHIVE_BYTES = 2 * 1024 * 1024
private const val REQUEST_TIMEOUT_MS = 300_000L

private const val PREVIEW_COUNT = 5

internal data class VerifiedIndexResult(val descriptor: IndexFileDescriptor, val index: FdroidIndex)

suspend fun main(args: Array<String>) {
    val publish = shouldPublish(args)

    val result = HttpClient(Java) {
        install(HttpTimeout) {
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }.use { client ->
        verifyRemoteIndex(client)
    }

    println("Verified F-Droid index: ${result.descriptor.name}")
    println("Size: ${result.descriptor.size} bytes")
    println("SHA-256: ${result.descriptor.sha256}")
    println("Packages in index: ${result.index.packages.size}")

    val rules = loadCategoryRules()
    val overrides = loadEditorialOverrides()
    val candidates = result.index.packages.map { (packageName, entry) ->
        entry.toCandidate(packageName, rules)
            .applyEditorialOverride(overrides[packageName])
    }

    val matchedOverrides = overrides.keys.intersect(result.index.packages.keys)
    val unmatchedOverrides = overrides.keys - matchedOverrides
    val ratedCount = candidates.count { it.ageRating != null }

    println("Editorial entries matched: ${matchedOverrides.size}/${overrides.size}")
    println("Candidates with confirmed age rating: $ratedCount")
    println("Candidates without confirmed age rating: ${candidates.size - ratedCount}")
    if (unmatchedOverrides.isNotEmpty()) {
        println("Editorial packages absent from index: ${unmatchedOverrides.sorted()}")
    }

    printCompletenessReport(candidates, matchedOverrides)

    val counts = candidates.groupingBy { it.categoryId }.eachCount()
    println("Candidates by category:")
    for (category in requiredCategories) {
        println("  ${category.id}: ${counts[category.id] ?: 0}")
    }
    println("  unassigned: ${counts[null] ?: 0}")

    candidates.sortedBy { it.packageName }.take(PREVIEW_COUNT).forEach { candidate ->
        println("${candidate.packageName} -> ${candidate.name ?: "(no name)"}")
        println("  Category: ${candidate.categoryId ?: "(unassigned)"}")
        println("  Icon: ${candidate.iconUrl}")
        println("  Phone screenshots: ${candidate.screenshots}")
        println("  APK: ${candidate.apkUrl}")
    }

    if (publish) {
        publishImportedCatalog(candidates)
    }
}

private fun publishImportedCatalog(candidates: List<CatalogCandidate>) {
    val governmentResource = requireNotNull(
        CatalogDto::class.java.getResourceAsStream("/government-catalog.json"),
    ) { "Missing government-catalog.json" }

    val governmentApps = governmentResource.bufferedReader(Charsets.UTF_8).use {
        Json.decodeFromString<CatalogDto>(it.readText()).apps
    }

    val demoRatings = listOf("0+", "6+", "8+", "12+", "16+", "18+")

    val apps = candidates.mapNotNull { candidate ->
        if (!candidate.ageRating.isNullOrBlank()) {
            return@mapNotNull candidate.toAppDtoOrNull()
        }

        val index = Math.floorMod(candidate.packageName.hashCode(), demoRatings.size)
        val card = candidate.copy(ageRating = demoRatings[index]).toAppDtoOrNull()
        card?.copy(
            description = "Возрастная маркировка демонстрационная.\n\n${card.description}",
        )
    }.sortedBy { it.packageName }

    check(apps.isNotEmpty()) {
        "No complete cards to publish. Previous catalog was preserved."
    }

    val target = Path.of("data", "catalog.json")

    val popularResource = requireNotNull(
        CatalogDto::class.java.getResourceAsStream("/popular-apps.json"),
    ) { "Missing popular-apps.json" }

    val popularIds = popularResource.bufferedReader(Charsets.UTF_8).use {
        Json.decodeFromString<List<String>>(it.readText())
    }

    val published = publishCatalog(
        CatalogDto(
            categories = requiredCategories.toList(),
            apps = apps + governmentApps,
            popularAppIds = popularIds,
        ),
        target,
    )

    println("Published ${published.apps.size} apps to ${target.toAbsolutePath()}")
    val publishedCounts = published.apps.groupingBy { it.categoryId }.eachCount()
    for (category in published.categories) {
        println("  ${category.id}: ${publishedCounts[category.id] ?: 0}")
    }
}

private fun printCompletenessReport(candidates: List<CatalogCandidate>, editorialPackages: Set<String>) {
    val missingCounts = sortedMapOf<String, Int>()
    var completeCount = 0

    for (candidate in candidates) {
        val missing = candidate.missingFields()

        if (missing.isEmpty()) {
            completeCount++
        }

        for (field in missing) {
            missingCounts[field] = missingCounts.getOrDefault(field, 0) + 1
        }

        if (candidate.packageName in editorialPackages) {
            val details = missing.joinToString().ifEmpty { "none" }
            println("Editorial candidate ${candidate.packageName}, missing fields: $details")
        }
    }

    println("Candidates with all required fields: $completeCount/${candidates.size}")
    println("Candidates missing each field:")
    for ((field, count) in missingCounts) {
        println("  $field: $count")
    }
}

internal suspend fun verifyRemoteIndex(client: HttpClient): VerifiedIndexResult {
    val descriptor = readRepositoryResponse(client, "$REPOSITORY_URL/entry.jar") { input ->
        val bytes = input.readNBytes(MAX_ARCHIVE_BYTES + 1)
        require(bytes.size <= MAX_ARCHIVE_BYTES) { "Downloaded entry.jar exceeds the size limit" }

        val archive = Files.createTempFile("rustor-fdroid-entry-", ".jar")
        try {
            Files.write(archive, bytes)
            readVerifiedIndexDescriptor(archive)
        } finally {
            Files.deleteIfExists(archive)
        }
    }

    val index = readRepositoryResponse(client, "$REPOSITORY_URL${descriptor.name}") { input ->
        readVerifiedIndex(input, descriptor)
    }

    return VerifiedIndexResult(descriptor, index)
}

private suspend fun <T> readRepositoryResponse(client: HttpClient, url: String, read: (InputStream) -> T): T =
    client.prepareGet(url).execute { response ->
        check(response.status == HttpStatusCode.OK) {
            "GET $url returned HTTP ${response.status.value}"
        }

        val channel = response.bodyAsChannel()
        withContext(Dispatchers.IO) {
            channel.toInputStream().use(read)
        }
    }

private fun shouldPublish(args: Array<String>): Boolean = when (args.toList()) {
    emptyList<String>() -> false
    listOf("--publish") -> true
    else -> error("Usage: verifyFdroidIndex [--publish]")
}
