package wiki.ecohub.ecoitems.pack.service.publish

import wiki.ecohub.ecoitems.pack.service.build.BuiltPack
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.HexFormat
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import wiki.ecohub.core.plugin.EcoPlugin

private const val CONNECT_TIMEOUT_SECONDS = 10L
private const val UPLOAD_TIMEOUT_SECONDS = 60L
private const val MAX_ERROR_BODY = 200
private val SUCCESS = 200..299
private val AMZ_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
private val DATE_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

/** Where and how to upload: the delivery.s3 section of pack.yml. */
data class S3Settings(
    val endpoint: String,
    val region: String,
    val bucket: String,
    val accessKey: String,
    val secretKey: String,
    val publicUrl: String,
    val publicRead: Boolean,
    val pathStyle: Boolean
)

/** A signed PUT: the host and path it goes to, and the headers that carry the signature. */
private class SignedPut(val host: String, val path: String, val headers: Map<String, String>)

private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

private fun hmac(key: ByteArray, data: String): ByteArray =
    Mac.getInstance("HmacSHA256").apply {
        init(SecretKeySpec(key, "HmacSHA256"))
    }.doFinal(data.encodeToByteArray())

private fun hex(bytes: ByteArray): String = HexFormat.of().formatHex(bytes)

/**
 * Uploads the pack to S3-compatible object storage (AWS, R2, MinIO, ...)
 * with a hand-rolled SigV4 PUT - no SDK. Objects are keyed by content hash,
 * so re-uploads of an unchanged pack overwrite themselves harmlessly.
 *
 * `sign`: SigV4 for a PUT of the key. The x-amz-acl header is signed too
 * when the object should be public.
 */
class S3Publisher(
    private val plugin: EcoPlugin,
    private val settings: S3Settings
) : PackPublisher {
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
        .build()

    private val endpointUri by lazy { URI.create(settings.endpoint) }
    private val host by lazy { endpointUri.host + if (endpointUri.port != -1) ":${endpointUri.port}" else "" }
    private val scheme by lazy { endpointUri.scheme ?: "https" }

    override fun publish(pack: BuiltPack): PublishedPack? {
        val isConfigured = settings.bucket.isNotEmpty() &&
            settings.accessKey.isNotEmpty() &&
            settings.secretKey.isNotEmpty()

        if (!isConfigured) {
            plugin.logger.severe("S3 delivery needs delivery.s3 bucket, access-key, and secret-key in pack.yml")
        }

        return if (isConfigured) upload(pack) else null
    }

    private fun upload(pack: BuiltPack): PublishedPack? {
        val key = "${pack.sha1}.zip"
        val payload = pack.file.readBytes()
        val signed = sign(key, hex(sha256(payload)))

        val request = HttpRequest.newBuilder(URI.create("$scheme://${signed.host}${signed.path}"))
            .apply { signed.headers.forEach { (name, value) -> header(name, value) } }
            .timeout(Duration.ofSeconds(UPLOAD_TIMEOUT_SECONDS))
            .PUT(HttpRequest.BodyPublishers.ofByteArray(payload))
            .build()

        val response = try {
            client.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (e: IOException) {
            plugin.logger.severe("S3 upload to ${signed.host} failed: $e")
            null
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            plugin.logger.severe("S3 upload to ${signed.host} failed: $e")
            null
        }
        val isSuccess = response != null && response.statusCode() in SUCCESS

        if (response != null && !isSuccess) {
            plugin.logger.severe(
                "S3 upload to ${signed.host} failed (${response.statusCode()}): ${response.body().take(MAX_ERROR_BODY)}"
            )
        }

        return if (isSuccess) PublishedPack("${publicBase()}/$key", pack) else null
    }

    private fun publicBase(): String = settings.publicUrl.ifEmpty {
        if (settings.pathStyle) "${settings.endpoint}/${settings.bucket}" else "$scheme://${settings.bucket}.$host"
    }.removeSuffix("/")

    private fun sign(key: String, payloadHash: String): SignedPut {
        val (requestHost, canonicalUri) = if (settings.pathStyle) {
            host to "/${settings.bucket}/$key"
        } else {
            "${settings.bucket}.$host" to "/$key"
        }

        val now = ZonedDateTime.now(ZoneOffset.UTC)
        val amzDate = now.format(AMZ_DATE)
        val dateStamp = now.format(DATE_STAMP)

        val headers = sortedMapOf(
            "host" to requestHost,
            "x-amz-content-sha256" to payloadHash,
            "x-amz-date" to amzDate
        )
        if (settings.publicRead) {
            headers["x-amz-acl"] = "public-read"
        }

        val signedHeaders = headers.keys.joinToString(";")
        val canonicalRequest = buildString {
            append("PUT\n").append(canonicalUri).append("\n\n")
            for ((name, value) in headers) {
                append(name).append(':').append(value).append('\n')
            }
            append('\n').append(signedHeaders).append('\n').append(payloadHash)
        }

        val scope = "$dateStamp/${settings.region}/s3/aws4_request"
        val stringToSign = "AWS4-HMAC-SHA256\n$amzDate\n$scope\n${hex(sha256(canonicalRequest.encodeToByteArray()))}"
        val signingKey = listOf(dateStamp, settings.region, "s3", "aws4_request")
            .fold("AWS4${settings.secretKey}".encodeToByteArray()) { current, part -> hmac(current, part) }
        val signature = hex(hmac(signingKey, stringToSign))

        val authorization = "AWS4-HMAC-SHA256 Credential=${settings.accessKey}/$scope, " +
            "SignedHeaders=$signedHeaders, Signature=$signature"

        return SignedPut(
            host = requestHost,
            path = canonicalUri,
            headers = headers.filterKeys { it != "host" } + ("Authorization" to authorization)
        )
    }
}
