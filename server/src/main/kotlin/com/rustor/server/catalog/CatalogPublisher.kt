package com.rustor.server.catalog

import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE

internal fun publishCatalog(catalog: CatalogDto, catalogFile: Path): CatalogDto {
    val selected = selectCatalogForPublication(catalog)
    val json = Json.encodeToString(selected)

    val target = catalogFile.toAbsolutePath()
    val directory = target.parent
    Files.createDirectories(directory)

    val temporaryFile = Files.createTempFile(directory, "catalog-", ".tmp")
    try {
        Files.writeString(temporaryFile, json)
        Files.move(temporaryFile, target, ATOMIC_MOVE)
    } finally {
        Files.deleteIfExists(temporaryFile)
    }

    return selected
}
