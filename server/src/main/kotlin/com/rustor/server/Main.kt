package com.rustor.server

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path

private const val SERVER_PORT = 8080

fun main() {
    val catalogFile = Path.of("data", "catalog.json")

    embeddedServer(
        factory = Netty,
        host = System.getenv("RUSTOR_BIND_HOST") ?: "127.0.0.1",
        port = SERVER_PORT,
    ) {
        catalogModule(catalogFile)
    }.start(wait = true)
}

fun Application.catalogModule(catalogFile: Path) {
    routing {
        get("/api/v1/catalog") {
            val catalog = try {
                withContext(Dispatchers.IO) {
                    Files.readAllBytes(catalogFile)
                }
            } catch (_: NoSuchFileException) {
                call.respond(HttpStatusCode.ServiceUnavailable)
                return@get
            }

            call.respondBytes(catalog, ContentType.Application.Json)
        }
    }
}
