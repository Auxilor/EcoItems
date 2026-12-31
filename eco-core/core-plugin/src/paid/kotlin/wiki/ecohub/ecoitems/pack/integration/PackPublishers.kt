package wiki.ecohub.ecoitems.pack.integration

import wiki.ecohub.ecoitems.pack.service.publish.ExternalPublisher
import wiki.ecohub.ecoitems.pack.service.publish.HostedPublisher
import wiki.ecohub.ecoitems.pack.service.publish.PackPublisher
import wiki.ecohub.ecoitems.pack.service.publish.S3Publisher
import wiki.ecohub.ecoitems.pack.service.publish.S3Settings
import wiki.ecohub.ecoitems.pack.service.publish.SelfHostedPublisher
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * The publisher the pack goes out through, for the delivery mode in pack.yml.
 *
 * The self-hosted server is reused across reloads (unless rebound) so in-flight downloads
 * survive; everything else is stateless.
 */
class PackPublishers(private val plugin: EcoPlugin) {
    private var publisher: PackPublisher? = null

    /** The publisher for [settings], reusing the current one where it can. */
    fun resolve(settings: PackSettings): PackPublisher? {
        val current = publisher
        if (current is SelfHostedPublisher && current.isBoundFor(settings)) {
            return current
        }

        shutdown()

        val created = when (settings.mode) {
            DeliveryMode.HOSTED -> HostedPublisher(plugin, settings.hostedUrl)
            DeliveryMode.SELF_HOSTED -> SelfHostedPublisher(
                plugin,
                settings.selfHostedBind,
                settings.selfHostedPort,
                settings.selfHostedPublicUrl
            )
            DeliveryMode.EXTERNAL -> ExternalPublisher(
                plugin = plugin,
                directory = settings.externalDirectory,
                url = settings.externalUrl
            )
            DeliveryMode.S3 -> S3Publisher(
                plugin = plugin,
                settings = S3Settings(
                    endpoint = settings.s3Endpoint,
                    region = settings.s3Region,
                    bucket = settings.s3Bucket,
                    accessKey = settings.s3AccessKey,
                    secretKey = settings.s3SecretKey,
                    publicUrl = settings.s3PublicUrl,
                    publicRead = settings.s3PublicRead,
                    pathStyle = settings.s3PathStyle
                )
            )
            DeliveryMode.NONE -> null
        }

        publisher = created
        return created
    }

    /** Stops the current publisher, if any. */
    fun shutdown() {
        publisher?.shutdown()
        publisher = null
    }
}

private fun SelfHostedPublisher.isBoundFor(settings: PackSettings): Boolean {
    val address = Triple(settings.selfHostedBind, settings.selfHostedPort, settings.selfHostedPublicUrl)
    return settings.mode == DeliveryMode.SELF_HOSTED && Triple(bind, port, publicUrl) == address
}
