package com.example.data.remote

import com.example.BuildConfig
import com.example.data.local.DriverSourceEntity
import com.example.data.local.RemoteReleaseEntity
import com.example.data.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class FetchResult(
    val releases: List<RemoteReleaseEntity>,
    val usedFallbackFeed: Boolean = false
)

data class DownloadResult(
    val bytesWritten: Long,
    val sha256: String
)

class DriverFeedClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val userAgent = "TurnipVault/${BuildConfig.VERSION_NAME} (Android; Handheld Driver Manager)"

    suspend fun fetchSource(source: DriverSourceEntity): Result<FetchResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val type = SourceType.fromString(source.type)
                when (type) {
                    SourceType.GITHUB -> fetchGitHubWithFallback(source)
                    SourceType.RSS -> {
                        val body = executeGet(source.url, accept = "application/atom+xml, application/rss+xml, application/xml, text/xml")
                        FetchResult(FeedParsers.parseRssOrAtomFeed(source, body))
                    }
                    SourceType.JSON_REPO -> {
                        val body = executeGet(source.url, accept = "application/json")
                        FetchResult(FeedParsers.parseJsonRepoFeed(source, body))
                    }
                }
            }
        }

    private fun fetchGitHubWithFallback(source: DriverSourceEntity): FetchResult {
        return try {
            val body = executeGet(
                url = source.url,
                accept = "application/vnd.github+json",
                githubHeaders = true
            )
            FetchResult(
                releases = FeedParsers.parseGitHubReleases(source, body),
                usedFallbackFeed = false
            )
        } catch (e: HttpStatusException) {
            // Gracefully fall back to the repository's Atom feed when GitHub API rate-limits (403/429)
            if ((e.code == 403 || e.code == 429) && FeedParsers.isSafeHttpsUrl(source.fallbackRssUrl)) {
                val xml = executeGet(
                    url = source.fallbackRssUrl,
                    accept = "application/atom+xml, application/xml, text/xml"
                )
                FetchResult(
                    releases = FeedParsers.parseRssOrAtomFeed(source, xml),
                    usedFallbackFeed = true
                )
            } else {
                throw e
            }
        }
    }

    suspend fun downloadToStream(
        url: String,
        outputStream: OutputStream,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit
    ): Result<DownloadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(FeedParsers.isSafeHttpsUrl(url)) { "Only HTTPS driver downloads are allowed." }
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, "Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Empty download response")
                val totalLength = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(16 * 1024)
                var bytesReadTotal = 0L
                var lastEmit = 0L

                body.byteStream().use { input ->
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        outputStream.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        bytesReadTotal += count
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L || bytesReadTotal == totalLength) {
                            lastEmit = now
                            onProgress(bytesReadTotal, totalLength)
                        }
                    }
                    outputStream.flush()
                }
                onProgress(bytesReadTotal, totalLength)
                val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
                DownloadResult(bytesWritten = bytesReadTotal, sha256 = sha256Hex)
            }
        }
    }

    private fun executeGet(
        url: String,
        accept: String,
        githubHeaders: Boolean = false
    ): String {
        require(FeedParsers.isSafeHttpsUrl(url)) { "Only HTTPS feed URLs are allowed." }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", accept)
        if (githubHeaders) {
            builder.header("X-GitHub-Api-Version", "2022-11-28")
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val hint = if (response.code == 403) "GitHub API rate limit reached" else "HTTP ${response.code}"
                throw HttpStatusException(response.code, hint)
            }
            return response.body?.string().orEmpty()
        }
    }

    class HttpStatusException(val code: Int, message: String) : IOException(message)
}
