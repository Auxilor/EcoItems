package wiki.ecohub.ecoitems.pack.service.publish

import com.sun.net.httpserver.HttpServer
import wiki.ecohub.ecoitems.pack.service.build.BuiltPack
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import wiki.ecohub.core.plugin.EcoPlugin

private const val HTTP_OK = 200
private const val HTTP_NOT_FOUND = 404
private const val NO_BODY = -1L
private const val KEPT_PACKS = 2
private const val SERVER_THREADS = 2

/**
 * Serves the pack over HTTP from the Minecraft server itself.
 *
 * The current and previous packs are both kept available so that players
 * mid-download during a reload don't hit a missing file.
 */
class SelfHostedPublisher(
    private val plugin: EcoPlugin,
    val bind: String,
    val port: Int,
    val publicUrl: String
) : PackPublisher {
    private val packs = ConcurrentHashMap<String, ByteArray>()
    private val history = ArrayDeque<String>()
    private var server: HttpServer? = null

    override fun publish(pack: BuiltPack): PublishedPack? {
        val isConfigured = publicUrl.isNotBlank()

        if (isConfigured) {
            remember(pack)
        } else {
            plugin.logger.severe(
                "Self-hosted pack delivery requires delivery.self-hosted.public-url to be set in pack.yml"
            )
        }

        val isServing = isConfigured && (server != null || start())
        return if (isServing) PublishedPack("$publicUrl/packs/${pack.sha1}.zip", pack) else null
    }

    private fun remember(pack: BuiltPack) {
        synchronized(history) {
            packs.computeIfAbsent(pack.sha1) { sha1 -> pack.file.readBytes().also { history.addLast(sha1) } }
            while (history.size > KEPT_PACKS) {
                packs.remove(history.removeFirst())
            }
        }
    }

    private fun start(): Boolean = try {
        val created = HttpServer.create(InetSocketAddress(bind, port), 0)
        created.executor = Executors.newFixedThreadPool(SERVER_THREADS)
        created.createContext("/packs/") { exchange ->
            val sha1 = exchange.requestURI.path
                .removePrefix("/packs/")
                .removeSuffix(".zip")

            val bytes = packs[sha1]
            exchange.use {
                if (bytes == null) {
                    exchange.sendResponseHeaders(HTTP_NOT_FOUND, NO_BODY)
                } else {
                    exchange.responseHeaders.add("Content-Type", "application/zip")
                    exchange.sendResponseHeaders(HTTP_OK, bytes.size.toLong())
                    exchange.responseBody.write(bytes)
                }
            }
        }
        created.start()
        server = created
        true
    } catch (e: Exception) {
        plugin.logger.severe("Could not start the pack server on $bind:$port: $e")
        false
    }

    override fun shutdown() {
        server?.stop(0)
        server = null
    }
}
