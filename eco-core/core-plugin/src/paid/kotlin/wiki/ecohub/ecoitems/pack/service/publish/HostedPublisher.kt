package wiki.ecohub.ecoitems.pack.service.publish

import com.google.gson.JsonParser
import wiki.ecohub.ecoitems.pack.service.build.BuiltPack
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import wiki.ecohub.core.plugin.EcoPlugin

private const val CONNECT_TIMEOUT_SECONDS = 10L
private const val UPLOAD_TIMEOUT_SECONDS = 60L
private const val HTTP_OK = 200
private const val MAX_ERROR_BODY = 200

/**
 * Uploads the pack to a packhost instance (packs.auxilor.io by default).
 */
class HostedPublisher(
    private val plugin: EcoPlugin,
    private val baseUrl: String
) : PackPublisher {
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
        .build()

    override fun publish(pack: BuiltPack): PublishedPack? {
        val request = HttpRequest.newBuilder(URI.create("$baseUrl/v1/packs"))
            .header("Content-Type", "application/zip")
            .header("User-Agent", "EcoItems/${plugin.description.version}")
            .timeout(Duration.ofSeconds(UPLOAD_TIMEOUT_SECONDS))
            .POST(HttpRequest.BodyPublishers.ofFile(pack.file.toPath()))
            .build()

        return runCatching {
            accept(pack, client.send(request, HttpResponse.BodyHandlers.ofString()))
        }.onFailure { error ->
            plugin.logger.severe("Pack upload to $baseUrl failed: $error")
        }.getOrNull()
    }

    private fun accept(pack: BuiltPack, response: HttpResponse<String>): PublishedPack? {
        val isOk = response.statusCode() == HTTP_OK
        val body = if (isOk) JsonParser.parseString(response.body()).asJsonObject else null
        val url = body?.run { get("url").asString }
        val remoteSha1 = body?.run { get("sha1").asString }

        if (!isOk) {
            plugin.logger.severe(
                "Pack upload to $baseUrl failed (${response.statusCode()}): ${response.body().take(MAX_ERROR_BODY)}"
            )
        } else if (remoteSha1 != pack.sha1) {
            plugin.logger.severe(
                "Pack upload to $baseUrl returned mismatched hash (${remoteSha1.orEmpty()}, expected ${pack.sha1})"
            )
        }

        return if (url != null && remoteSha1 == pack.sha1) PublishedPack(url, pack) else null
    }
}
