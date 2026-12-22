package io.github.nianztianp.yurusaka.data.update

import io.github.nianztianp.yurusaka.core.update.VersionName
import io.github.nianztianp.yurusaka.core.update.VersionOrder
import io.github.nianztianp.yurusaka.data.google.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.Request
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/** The newest release of the app on GitHub: what the updater offers. */
data class ReleaseInfo(
    val tag: String,
    val versionName: String,
    val assetId: Long,
    val assetName: String,
    val sizeBytes: Long,
    val notes: String,
)

/** Why the release lookup or download failed in a way the user can act on. Plain network errors are [IOException]s. */
class UpdateException(val kind: Kind, message: String? = null) : IOException(message) {
    enum class Kind { UNAUTHORIZED, NOT_FOUND, NO_RELEASE, NO_APK, SERVER, BAD_RESPONSE }
}

/**
 * Looks up and downloads the release APK from GitHub Releases of the public repository, anonymously or with an
 * optional read-only token entered in Settings. The token is only ever sent to [baseUrl]; the download redirects to
 * another host and OkHttp drops the `Authorization` header on that hop.
 *
 * [client] is a [Call.Factory] and [baseUrl] a parameter so tests can point it at a MockWebServer. Use a plain client:
 * the shared app client carries the Google key and the request log.
 */
class GithubReleaseApi(
    private val client: Call.Factory,
    private val json: Json,
    private val baseUrl: HttpUrl,
    private val repository: String = REPOSITORY,
) {
    /**
     * The release the updater offers. [includePreviews] off: GitHub's latest published (non-draft, non-prerelease)
     * release, as before. On: the highest of the 30 newest releases by [VersionOrder] (stable `0.3.0` beats its own
     * `0.3.0-dev.N`), skipping drafts, releases without an APK and tags that are not versions.
     */
    suspend fun latest(token: String, includePreviews: Boolean = false): ReleaseInfo {
        val request = if (includePreviews) {
            base("repos/$repository/releases", token).url(
                baseUrl.newBuilder().addEncodedPathSegments("repos/$repository/releases")
                    .addQueryParameter("per_page", LIST_SIZE.toString()).build(),
            )
        } else {
            base("repos/$repository/releases/latest", token)
        }.header("Accept", ACCEPT_JSON).build()
        client.newCall(request).await().use { response ->
            val text = response.body.string()
            if (response.code == 404) throw notFoundKind(token)
            if (!response.isSuccessful) throw failure(response.code)
            try {
                if (!includePreviews) return toInfo(json.decodeFromString<ReleaseDto>(text))
                val best = json.decodeFromString<List<ReleaseDto>>(text)
                    .filter { !it.draft && VersionOrder.parse(it.tagName) != null && it.apk() != null }
                    .maxByOrNull { VersionOrder.parse(it.tagName)!! }
                    ?: throw UpdateException(UpdateException.Kind.NO_RELEASE, "no release with an APK")
                return toInfo(best)
            } catch (e: IllegalArgumentException) {
                throw UpdateException(UpdateException.Kind.BAD_RESPONSE, e.message.orEmpty().take(160))
            }
        }
    }

    private fun toInfo(dto: ReleaseDto): ReleaseInfo {
        val asset = dto.apk() ?: throw UpdateException(UpdateException.Kind.NO_APK)
        val version = VersionOrder.parse(dto.tagName)?.toString()
            ?: VersionName.parse(dto.tagName)?.joinToString(".")
            ?: throw UpdateException(UpdateException.Kind.BAD_RESPONSE, "tag ${dto.tagName}")
        return ReleaseInfo(dto.tagName, version, asset.id, asset.name, asset.size, dto.body.orEmpty().trim())
    }

    /**
     * Downloads [release]'s APK into [target] (written to a temporary file next to it first, so a cut connection never
     * leaves a half file under the final name). [onProgress] gets (bytes so far, total bytes or -1).
     */
    suspend fun download(release: ReleaseInfo, token: String, target: File, onProgress: (Long, Long) -> Unit) {
        val request = base("repos/$repository/releases/assets/${release.assetId}", token)
            .header("Accept", "application/octet-stream")
            .build()
        client.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw failure(response.code)
            val total = response.body.contentLength().takeIf { it > 0 } ?: release.sizeBytes.takeIf { it > 0 } ?: -1L
            val part = File(target.parentFile, target.name + ".part")
            withContext(Dispatchers.IO) {
                target.parentFile?.mkdirs()
                var done = 0L
                try {
                    part.outputStream().use { out ->
                        response.body.byteStream().use { input ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                done += n
                                onProgress(done, total)
                            }
                        }
                    }
                    val expected = release.sizeBytes.takeIf { it > 0 } ?: total
                    if (expected > 0 && done != expected) throw IOException("download is $done bytes, expected $expected")
                    if (!part.renameTo(target)) throw IOException("cannot move the download into place")
                } finally {
                    part.delete()
                }
            }
        }
    }

    /**
     * `releases/latest` (and the list) answers 404 both for "no release yet" and for "this token cannot see the repository" (a private
     * repository hides itself). One more request tells them apart: the repository itself is readable → no release.
     */
    private suspend fun notFoundKind(token: String): UpdateException {
        val visible = try {
            client.newCall(base("repos/$repository", token).header("Accept", ACCEPT_JSON).build()).await().use { it.isSuccessful }
        } catch (_: IOException) {
            false
        }
        return if (visible) UpdateException(UpdateException.Kind.NO_RELEASE, "HTTP 404, repository visible")
        else UpdateException(UpdateException.Kind.NOT_FOUND, "HTTP 404")
    }

    private fun base(path: String, token: String): Request.Builder = Request.Builder()
        .url(baseUrl.newBuilder().addEncodedPathSegments(path).build())
        .header("X-GitHub-Api-Version", "2022-11-28")
        .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }

    // A private repository answers 404 (not 403) to a token that cannot see it, so 404 means "no release, or no access".
    private fun failure(code: Int) = when {
        code == 401 || code == 403 -> UpdateException(UpdateException.Kind.UNAUTHORIZED, "HTTP $code")
        code == 404 -> UpdateException(UpdateException.Kind.NOT_FOUND, "HTTP 404")
        else -> UpdateException(UpdateException.Kind.SERVER, "HTTP $code")
    }

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        val body: String? = null,
        val draft: Boolean = false,
        val assets: List<AssetDto> = emptyList(),
    ) {
        fun apk(): AssetDto? = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && it.state != "open" }
    }

    @Serializable
    private data class AssetDto(val id: Long = 0, val name: String = "", val size: Long = 0, val state: String? = null)

    companion object {
        /** The repository whose releases carry the APKs (public; an optional token in Settings is sent along). */
        const val REPOSITORY = "nianztianp/yurusaka"
        const val DEFAULT_BASE_URL = "https://api.github.com/"
        private const val ACCEPT_JSON = "application/vnd.github+json"
        private const val LIST_SIZE = 30
        private const val BUFFER_BYTES = 64 * 1024
    }
}
