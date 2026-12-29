package com.example.data.remote

import com.example.data.local.DriverSourceEntity
import com.example.data.local.RemoteReleaseEntity
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object FeedParsers {

    private val driverExtensions = listOf(".adpkg.zip", ".zip", ".wcp")
    private val ignoredAssetKeywords = listOf("source", "symbols", "debuginfo", "checksum", "sha256")
    private val mesaVersionRegex = Regex("""(?i)(?:mesa[-_\s]*)?v?(\d{2}\.\d+\.\d+(?:[-._]?r(?:ev)?\d+)?|\d{2}\.\d+(?:[-._]?r(?:ev)?\d+)?)""")
    private val revisionRegex = Regex("""(?i)(?:^|[^a-z])(?:r|rev|t|v)(\d{1,3})(?:[-._\s]|$)""")
    private val hrefZipRegex = Regex("""https://[^\s"'<>]+?\.(?:adpkg\.zip|zip|wcp)""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("""<[^>]+>""")

    fun isSafeHttpsUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeGitHubInput(rawUrl: String): Pair<String, String>? {
        val trimmed = rawUrl.trim().removeSuffix("/")
        // Accepts "owner/repo"
        val shortMatch = Regex("""^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$""").matchEntire(trimmed)
        if (shortMatch != null) {
            val owner = shortMatch.groupValues[1]
            val repo = shortMatch.groupValues[2]
            return "https://api.github.com/repos/$owner/$repo/releases?per_page=15" to
                "https://github.com/$owner/$repo/releases.atom"
        }
        // Accepts "https://github.com/owner/repo" or ".../releases"
        val webMatch = Regex("""^https://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/.*)?$""").matchEntire(trimmed)
        if (webMatch != null) {
            val owner = webMatch.groupValues[1]
            val repo = webMatch.groupValues[2].removeSuffix(".git")
            return "https://api.github.com/repos/$owner/$repo/releases?per_page=15" to
                "https://github.com/$owner/$repo/releases.atom"
        }
        // Accepts direct api.github.com URL
        val apiMatch = Regex("""^https://api\.github\.com/repos/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/releases.*$""").matchEntire(trimmed)
        if (apiMatch != null) {
            val owner = apiMatch.groupValues[1]
            val repo = apiMatch.groupValues[2]
            return trimmed to "https://github.com/$owner/$repo/releases.atom"
        }
        return null
    }

    fun extractGitHubMaintainer(url: String): String {
        val api = Regex("""api\.github\.com/repos/([^/]+)/""").find(url)
        if (api != null) return api.groupValues[1]
        val web = Regex("""github\.com/([^/]+)/""").find(url)
        if (web != null) return web.groupValues[1]
        return try {
            URI(url).host?.removePrefix("www.") ?: "Custom"
        } catch (_: Exception) {
            "Custom"
        }
    }

    fun parseGitHubReleases(
        source: DriverSourceEntity,
        jsonBody: String,
        fetchedAt: Long = System.currentTimeMillis()
    ): List<RemoteReleaseEntity> {
        val array = JSONArray(jsonBody)
        val results = mutableListOf<RemoteReleaseEntity>()

        for (i in 0 until array.length()) {
            val rel = array.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue

            val tagName = rel.optString("tag_name").ifBlank { rel.optString("name") }.trim()
            val relName = rel.optString("name").ifBlank { tagName }.trim()
            val htmlUrl = rel.optString("html_url").trim()
            val body = rel.optString("body").trim()
            val publishedAt = parseIsoTimestamp(rel.optString("published_at"))
            val isPrerelease = rel.optBoolean("prerelease", false)

            val assets = rel.optJSONArray("assets") ?: JSONArray()
            val driverAssets = mutableListOf<JSONObject>()
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val assetName = asset.optString("name").trim()
                val dlUrl = asset.optString("browser_download_url").trim()
                if (isDriverAsset(assetName) && isSafeHttpsUrl(dlUrl)) {
                    driverAssets.add(asset)
                }
            }

            if (driverAssets.isEmpty()) {
                // Keep release as metadata entry if it mentions turnip/adreno
                val combined = "$tagName $relName $body".lowercase(Locale.US)
                if (combined.contains("turnip") || combined.contains("adreno") || combined.contains("vulkan")) {
                    val archTags = extractArchTags("$relName $tagName $body")
                    val isWinlator = isWinlatorLabel("$relName $tagName ${source.name}")
                    val versionLabel = extractVersionLabel(tagName, relName)
                    val trackKey = buildTrackKey(source.maintainer, relName, isWinlator)
                    results.add(
                        RemoteReleaseEntity(
                            id = "${source.id}::${tagName.lowercase(Locale.US)}::page",
                            sourceId = source.id,
                            sourceName = source.name,
                            maintainer = source.maintainer,
                            trackKey = trackKey,
                            releaseTag = tagName,
                            title = relName,
                            assetName = "",
                            downloadUrl = "",
                            htmlUrl = if (isSafeHttpsUrl(htmlUrl)) htmlUrl else source.fallbackRssUrl,
                            assetSizeBytes = 0L,
                            publishedAt = publishedAt,
                            changelog = body.take(2500),
                            archTagsCsv = archTags.joinToString(","),
                            versionCodeLabel = versionLabel,
                            isPrerelease = isPrerelease,
                            isWinlatorBuild = isWinlator,
                            fetchedAt = fetchedAt
                        )
                    )
                }
                continue
            }

            // Cap excessive asset spam per single release at 6 relevant packages
            for (asset in driverAssets.take(6)) {
                val assetName = asset.optString("name").trim()
                val downloadUrl = asset.optString("browser_download_url").trim()
                val sizeBytes = asset.optLong("size", 0L)
                val label = if (driverAssets.size == 1) {
                    relName
                } else {
                    assetName.removeSuffix(".adpkg.zip").removeSuffix(".zip").replace('_', ' ')
                }
                val isWinlator = isWinlatorLabel("$assetName $relName ${source.name}")
                val archTags = extractArchTags("$assetName $relName $tagName $body")
                val versionLabel = extractVersionLabel(tagName, assetName)
                val trackKey = buildTrackKey(source.maintainer, assetName, isWinlator)

                results.add(
                    RemoteReleaseEntity(
                        id = "${source.id}::${tagName.lowercase(Locale.US)}::${assetName.lowercase(Locale.US)}",
                        sourceId = source.id,
                        sourceName = source.name,
                        maintainer = source.maintainer,
                        trackKey = trackKey,
                        releaseTag = tagName,
                        title = label,
                        assetName = assetName,
                        downloadUrl = downloadUrl,
                        htmlUrl = if (isSafeHttpsUrl(htmlUrl)) htmlUrl else downloadUrl,
                        assetSizeBytes = sizeBytes,
                        publishedAt = publishedAt,
                        changelog = body.take(2500),
                        archTagsCsv = archTags.joinToString(","),
                        versionCodeLabel = versionLabel,
                        isPrerelease = isPrerelease,
                        isWinlatorBuild = isWinlator,
                        fetchedAt = fetchedAt
                    )
                )
            }
        }
        return results
    }

    fun parseRssOrAtomFeed(
        source: DriverSourceEntity,
        xmlBody: String,
        fetchedAt: Long = System.currentTimeMillis()
    ): List<RemoteReleaseEntity> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlBody))

        val results = mutableListOf<RemoteReleaseEntity>()
        var inEntry = false
        var currentTag = ""
        var title = ""
        var link = ""
        var enclosureUrl = ""
        var enclosureSize = 0L
        var summary = ""
        var updated = ""
        var entryId = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase(Locale.US)
                    currentTag = name
                    if (name == "entry" || name == "item") {
                        inEntry = true
                        title = ""
                        link = ""
                        enclosureUrl = ""
                        enclosureSize = 0L
                        summary = ""
                        updated = ""
                        entryId = ""
                    } else if (inEntry && name == "link") {
                        val href = parser.getAttributeValue(null, "href").orEmpty()
                        val rel = parser.getAttributeValue(null, "rel").orEmpty()
                        if (href.isNotBlank() && (rel.isBlank() || rel == "alternate")) {
                            link = href.trim()
                        }
                    } else if (inEntry && name == "enclosure") {
                        val url = parser.getAttributeValue(null, "url").orEmpty().trim()
                        val length = parser.getAttributeValue(null, "length")?.toLongOrNull() ?: 0L
                        if (isSafeHttpsUrl(url)) {
                            enclosureUrl = url
                            enclosureSize = length
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inEntry) {
                        val text = parser.text.orEmpty()
                        when (currentTag) {
                            "title" -> title += text
                            "link" -> if (link.isBlank()) link += text
                            "id", "guid" -> entryId += text
                            "content", "summary", "description" -> summary += text
                            "updated", "published", "pubdate", "dc:date" -> if (updated.isBlank()) updated += text
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase(Locale.US)
                    if (name == "entry" || name == "item") {
                        inEntry = false
                        val cleanTitle = title.trim()
                        val cleanLink = link.trim()
                        val rawContent = summary.trim()
                        val plainNotes = decodeBasicHtml(rawContent).take(2500)
                        val extractedZip = if (enclosureUrl.isNotBlank()) {
                            enclosureUrl
                        } else {
                            hrefZipRegex.find(rawContent)?.value.orEmpty()
                        }
                        val validDownload = if (isSafeHttpsUrl(extractedZip)) extractedZip else ""
                        val assetName = if (validDownload.isNotBlank()) {
                            validDownload.substringAfterLast('/').substringBefore('?')
                        } else {
                            ""
                        }
                        val timestamp = parseAnyDate(updated.trim())
                        val tag = cleanTitle.ifBlank { entryId.substringAfterLast('/').trim() }
                        val isWinlator = isWinlatorLabel("$cleanTitle $assetName ${source.name}")
                        val archTags = extractArchTags("$cleanTitle $assetName $plainNotes")
                        val versionLabel = extractVersionLabel(tag, assetName.ifBlank { cleanTitle })
                        val trackKey = buildTrackKey(source.maintainer, assetName.ifBlank { cleanTitle }, isWinlator)

                        if (cleanTitle.isNotBlank() || validDownload.isNotBlank()) {
                            val keySeed = (entryId.ifBlank { cleanLink.ifBlank { cleanTitle } }).hashCode().toUInt().toString(16)
                            results.add(
                                RemoteReleaseEntity(
                                    id = "${source.id}::rss::$keySeed",
                                    sourceId = source.id,
                                    sourceName = source.name,
                                    maintainer = source.maintainer,
                                    trackKey = trackKey,
                                    releaseTag = tag,
                                    title = cleanTitle.ifBlank { assetName },
                                    assetName = assetName,
                                    downloadUrl = validDownload,
                                    htmlUrl = if (isSafeHttpsUrl(cleanLink)) cleanLink else validDownload,
                                    assetSizeBytes = enclosureSize,
                                    publishedAt = timestamp,
                                    changelog = plainNotes,
                                    archTagsCsv = archTags.joinToString(","),
                                    versionCodeLabel = versionLabel,
                                    isPrerelease = cleanTitle.contains("beta", ignoreCase = true) ||
                                        cleanTitle.contains("rc", ignoreCase = true) ||
                                        cleanTitle.contains("nightly", ignoreCase = true),
                                    isWinlatorBuild = isWinlator,
                                    fetchedAt = fetchedAt
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return results
    }

    fun parseJsonRepoFeed(
        source: DriverSourceEntity,
        jsonBody: String,
        fetchedAt: Long = System.currentTimeMillis()
    ): List<RemoteReleaseEntity> {
        val trimmed = jsonBody.trim()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("drivers")
                ?: root.optJSONArray("releases")
                ?: root.optJSONArray("items")
                ?: root.optJSONArray("packages")
                ?: JSONArray()
        }

        val results = mutableListOf<RemoteReleaseEntity>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name")
                .ifBlank { obj.optString("title") }
                .ifBlank { obj.optString("id") }
                .trim()
            val version = obj.optString("version")
                .ifBlank { obj.optString("tag") }
                .ifBlank { obj.optString("driverVersion") }
                .trim()
            val downloadUrl = obj.optString("download_url")
                .ifBlank { obj.optString("downloadUrl") }
                .ifBlank { obj.optString("url") }
                .ifBlank { obj.optString("link") }
                .trim()
            if (name.isBlank() || !isSafeHttpsUrl(downloadUrl)) continue

            val htmlUrl = obj.optString("page_url")
                .ifBlank { obj.optString("homepage") }
                .ifBlank { downloadUrl }
                .trim()
            val notes = obj.optString("notes")
                .ifBlank { obj.optString("description") }
                .ifBlank { obj.optString("changelog") }
                .trim()
            val author = obj.optString("author")
                .ifBlank { obj.optString("maintainer") }
                .ifBlank { source.maintainer }
                .trim()
            val archHint = obj.optString("arch")
                .ifBlank { obj.optString("chipset") }
                .ifBlank { obj.optString("gpu") }
            val sizeBytes = obj.optLong("size", obj.optLong("sizeBytes", 0L))
            val dateRaw = obj.optString("date").ifBlank { obj.optString("published_at") }
            val publishedAt = parseAnyDate(dateRaw)
            val assetName = obj.optString("fileName")
                .ifBlank { downloadUrl.substringAfterLast('/').substringBefore('?') }
            val isWinlator = isWinlatorLabel("$name $assetName $archHint ${source.name}")
            val archTags = extractArchTags("$name $assetName $archHint $notes")
            val versionLabel = version.ifBlank { extractVersionLabel(name, assetName) }
            val trackKey = buildTrackKey(author, name.ifBlank { assetName }, isWinlator)

            results.add(
                RemoteReleaseEntity(
                    id = "${source.id}::json::${name.lowercase(Locale.US)}::${version.lowercase(Locale.US)}",
                    sourceId = source.id,
                    sourceName = source.name,
                    maintainer = author,
                    trackKey = trackKey,
                    releaseTag = version.ifBlank { name },
                    title = name,
                    assetName = assetName,
                    downloadUrl = downloadUrl,
                    htmlUrl = if (isSafeHttpsUrl(htmlUrl)) htmlUrl else downloadUrl,
                    assetSizeBytes = sizeBytes,
                    publishedAt = publishedAt,
                    changelog = notes.take(2500),
                    archTagsCsv = archTags.joinToString(","),
                    versionCodeLabel = versionLabel,
                    isPrerelease = version.contains("rc", ignoreCase = true) ||
                        version.contains("beta", ignoreCase = true) ||
                        name.contains("test", ignoreCase = true),
                    isWinlatorBuild = isWinlator,
                    fetchedAt = fetchedAt
                )
            )
        }
        return results
    }

    fun isDriverAsset(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        if (ignoredAssetKeywords.any { lower.contains(it) }) return false
        return driverExtensions.any { lower.endsWith(it) }
    }

    fun isWinlatorLabel(text: String): Boolean {
        val lower = text.lowercase(Locale.US)
        return lower.contains("winlator") || lower.contains("bionic") || lower.endsWith(".wcp")
    }

    fun extractArchTags(text: String): List<String> {
        val lower = text.lowercase(Locale.US)
        val tags = linkedSetOf<String>()
        if (lower.contains("a8xx") || lower.contains("a800") || lower.contains("a830") ||
            lower.contains("8 elite") || lower.contains("830") || lower.contains("gen 4") ||
            lower.contains("adreno 8") || lower.contains("gen8")
        ) {
            tags.add("A8xx")
        }
        if (lower.contains("a7xx") || lower.contains("a740") || lower.contains("a730") ||
            lower.contains("a750") || lower.contains("a710") || lower.contains("a720") ||
            lower.contains("8 gen 2") || lower.contains("8 gen 3") || lower.contains("adreno 7") ||
            lower.contains("thor") || lower.contains("g2x") || lower.contains("gen7")
        ) {
            tags.add("A7xx")
        }
        if (lower.contains("a6xx") || lower.contains("a650") || lower.contains("a640") ||
            lower.contains("a660") || lower.contains("adreno 6") || lower.contains("sd865") ||
            lower.contains("865") || lower.contains("gen6")
        ) {
            tags.add("A6xx")
        }
        if (lower.contains("winlator") || lower.contains("bionic") || lower.endsWith(".wcp")) {
            tags.add("Winlator")
        }
        if (lower.contains("zink")) {
            tags.add("Zink")
        }
        if (lower.contains("qualcomm") || lower.contains("qcom") || lower.contains("adreno_")) {
            tags.add("Qualcomm")
        }
        // Standard unified Turnip releases support A6xx & A7xx by default when no narrow arch is listed
        if (tags.isEmpty() && lower.contains("turnip")) {
            tags.add("A6xx")
            tags.add("A7xx")
        }
        if (tags.isEmpty()) {
            tags.add("A7xx")
        }
        return tags.toList()
    }

    fun extractVersionLabel(tag: String, fileName: String): String {
        val mesaMatch = mesaVersionRegex.find(tag) ?: mesaVersionRegex.find(fileName)
        if (mesaMatch != null) return "v${mesaMatch.groupValues[1]}"
        val revMatch = revisionRegex.find(tag) ?: revisionRegex.find(fileName)
        if (revMatch != null) return "r${revMatch.groupValues[1]}"
        return tag.take(18).ifBlank { "latest" }
    }

    fun buildTrackKey(maintainer: String, nameOrFile: String, isWinlator: Boolean): String {
        val normMaintainer = maintainer.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "")
        val lower = nameOrFile.lowercase(Locale.US)
        val flavor = when {
            isWinlator -> "winlator"
            lower.contains("zink") -> "zink"
            lower.contains("qualcomm") || lower.contains("qcom") -> "qualcomm"
            lower.contains("gmem") -> "turnip-gmem"
            lower.contains("sysmem") -> "turnip-sysmem"
            lower.contains("a710") || lower.contains("a720") -> "turnip-a7xx-fix"
            lower.contains("a8xx") || lower.contains("a830") -> "turnip-a8xx"
            lower.contains("autotuner") -> "turnip-autotuner"
            lower.contains("aggressive") -> "turnip-aggressive"
            lower.contains("purple") || lower.contains("t30") -> "purple-turnip"
            else -> "turnip"
        }
        return "$normMaintainer::$flavor"
    }

    /**
     * Compares two driver version strings (e.g., "v26.1.0-r2" vs "v25.3.0-r9" or "r22" vs "r18").
     * Returns >0 if candidate is newer than installed, <0 if older, 0 if indeterminate/equal.
     */
    fun compareVersions(candidate: String, installed: String): Int {
        val cNorm = candidate.trim().lowercase(Locale.US)
        val iNorm = installed.trim().lowercase(Locale.US)
        if (cNorm == iNorm || cNorm.isEmpty() || iNorm.isEmpty()) return 0

        val cNums = Regex("""\d+""").findAll(cNorm).mapNotNull { it.value.toIntOrNull() }.toList()
        val iNums = Regex("""\d+""").findAll(iNorm).mapNotNull { it.value.toIntOrNull() }.toList()
        if (cNums.isEmpty() || iNums.isEmpty()) return 0

        val maxLen = maxOf(cNums.size, iNums.size)
        for (idx in 0 until maxLen) {
            val cVal = cNums.getOrElse(idx) { 0 }
            val iVal = iNums.getOrElse(idx) { 0 }
            if (cVal != iVal) return cVal.compareTo(iVal)
        }
        return 0
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .replace(Regex("""\.{2,}"""), ".")
            .trim('.', '_', '-')
        if (base.isEmpty()) return "turnip_driver.zip"
        return if (isDriverAsset(base)) base else "$base.zip"
    }

    fun parseIsoTimestamp(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = fmt.parse(raw.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun parseAnyDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        val iso = parseIsoTimestamp(raw)
        if (iso > 0L) return iso
        val rfcPatterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz"
        )
        for (pattern in rfcPatterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                val parsed = fmt.parse(raw.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun decodeBasicHtml(raw: String): String {
        return raw
            .replace(htmlTagRegex, " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
