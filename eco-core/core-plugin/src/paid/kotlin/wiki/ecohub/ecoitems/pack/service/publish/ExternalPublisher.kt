package wiki.ecohub.ecoitems.pack.service.publish

import wiki.ecohub.ecoitems.pack.service.build.BuiltPack
import java.io.File
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * Exports the pack to a directory for the admin to host themselves (on a CDN,
 * web server, etc). The public URL of the exported zip goes in pack.yml.
 */
class ExternalPublisher(
    private val plugin: EcoPlugin,
    private val directory: String,
    private val url: String
) : PackPublisher {
    override fun publish(pack: BuiltPack): PublishedPack? {
        val dir = File(directory).takeIf { it.isAbsolute } ?: plugin.dataFolder.resolve(directory)

        val exported = try {
            dir.mkdirs()
            pack.file.copyTo(dir.resolve("pack.zip"), overwrite = true)
            true
        } catch (e: Exception) {
            plugin.logger.severe("Could not export pack to $dir: $e")
            false
        }

        if (exported && url.isBlank()) {
            plugin.logger.info(
                "Exported pack to ${dir.resolve("pack.zip")} (sha1 ${pack.sha1}); " +
                    "set delivery.external.url to deliver it to players"
            )
        }

        return if (exported && url.isNotBlank()) PublishedPack(url, pack) else null
    }
}
