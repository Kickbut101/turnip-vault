package com.example.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.InstalledDriverEntity
import com.example.data.model.OrganizationMode
import com.example.data.model.ParsedZipMeta
import com.example.data.remote.FeedParsers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

data class SavedVaultFile(
    val uriString: String,
    val fileName: String,
    val relativeFolder: String,
    val sizeBytes: Long,
    val meta: ParsedZipMeta?
)

/**
 * Manages the user's dedicated local driver folder using Android Storage Access Framework (SAF).
 * Requires zero broad storage permissions (Play Policy & Creator Program compliant).
 */
class VaultFolderManager(private val context: Context) {

    fun persistTreePermission(treeUri: Uri): String {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
            // Some virtual document providers do not grant persistable flags
        }
        return resolveDisplayName(treeUri)
    }

    fun resolveDisplayName(treeUri: Uri): String {
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val docName = doc?.name?.takeIf { it.isNotBlank() }
        if (docName != null) return docName
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            docId.substringAfter(':').ifBlank { docId }
        } catch (_: Exception) {
            treeUri.lastPathSegment ?: "Turnip Vault"
        }
    }

    fun isTreeAccessible(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        return try {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString))
            tree != null && tree.exists() && tree.canWrite()
        } catch (_: Exception) {
            false
        }
    }

    fun computeTargetFolder(
        mode: OrganizationMode,
        maintainer: String,
        archTags: List<String>,
        isArchived: Boolean = false
    ): String {
        if (isArchived) return "_Archive"
        return when (mode) {
            OrganizationMode.FLAT -> ""
            OrganizationMode.BY_MAINTAINER -> sanitizeFolderSegment(maintainer.ifBlank { "Community" })
            OrganizationMode.BY_ARCH -> {
                val primary = when {
                    archTags.any { it.equals("Winlator", ignoreCase = true) } -> "Winlator"
                    archTags.any { it.equals("A8xx", ignoreCase = true) } &&
                        !archTags.any { it.equals("A7xx", ignoreCase = true) } -> "Adreno_8xx"
                    archTags.any { it.equals("A7xx", ignoreCase = true) } -> "Adreno_7xx"
                    archTags.any { it.equals("A6xx", ignoreCase = true) } -> "Adreno_6xx"
                    else -> "Unified"
                }
                primary
            }
        }
    }

    /**
     * Opens a writable OutputStream in the user's dedicated SAF vault folder (or internal app
     * files fallback if no folder has been chosen yet).
     */
    suspend fun writeDriverFile(
        treeUriString: String?,
        relativeFolder: String,
        desiredFileName: String,
        writer: suspend (OutputStream) -> Unit
    ): Result<SavedVaultFile> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = FeedParsers.sanitizeFileName(desiredFileName)
            val useSaf = isTreeAccessible(treeUriString)

            if (useSaf) {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString!!))
                    ?: error("Vault folder is no longer accessible.")
                val targetDir = getOrCreateSubfolder(root, relativeFolder)
                // Remove existing same-name file before rewriting
                targetDir.findFile(safeName)?.delete()
                val mime = if (safeName.endsWith(".zip", ignoreCase = true)) {
                    "application/zip"
                } else {
                    "application/octet-stream"
                }
                val newFile = targetDir.createFile(mime, safeName)
                    ?: error("Unable to create file in vault folder.")
                val out = context.contentResolver.openOutputStream(newFile.uri, "wt")
                    ?: error("Unable to open output stream for $safeName")
                out.use { writer(it) }

                val meta = context.contentResolver.openInputStream(newFile.uri)?.use {
                    extractAdrenoMetaFromZip(it)
                }
                SavedVaultFile(
                    uriString = newFile.uri.toString(),
                    fileName = newFile.name ?: safeName,
                    relativeFolder = relativeFolder,
                    sizeBytes = newFile.length(),
                    meta = meta
                )
            } else {
                // App-private fallback vault so users can test downloads immediately before picking an external folder
                val baseDir = File(context.filesDir, "vault").apply { mkdirs() }
                val targetDir = if (relativeFolder.isNotBlank()) {
                    File(baseDir, sanitizeFolderSegment(relativeFolder)).apply { mkdirs() }
                } else baseDir
                val targetFile = File(targetDir, safeName)
                targetFile.outputStream().use { writer(it) }
                val meta = targetFile.inputStream().use { extractAdrenoMetaFromZip(it) }
                SavedVaultFile(
                    uriString = Uri.fromFile(targetFile).toString(),
                    fileName = safeName,
                    relativeFolder = relativeFolder,
                    sizeBytes = targetFile.length(),
                    meta = meta
                )
            }
        }
    }

    suspend fun importExternalZip(
        sourceUri: Uri,
        treeUriString: String?,
        orgMode: OrganizationMode
    ): Result<InstalledDriverEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceDoc = DocumentFile.fromSingleUri(context, sourceUri)
            val originalName = FeedParsers.sanitizeFileName(
                sourceDoc?.name ?: sourceUri.lastPathSegment ?: "imported_turnip.zip"
            )
            // Peek meta.json first to determine smart subfolder organization
            val peekMeta = context.contentResolver.openInputStream(sourceUri)?.use {
                extractAdrenoMetaFromZip(it)
            }
            val inferredMaintainer = inferMaintainer(originalName, peekMeta)
            val archTags = FeedParsers.extractArchTags(
                "$originalName ${peekMeta?.name.orEmpty()} ${peekMeta?.description.orEmpty()}"
            )
            val relativeFolder = computeTargetFolder(orgMode, inferredMaintainer, archTags)

            var sha256Hex = ""
            val saved = writeDriverFile(treeUriString, relativeFolder, originalName) { out ->
                val digest = MessageDigest.getInstance("SHA-256")
                val input = context.contentResolver.openInputStream(sourceUri)
                    ?: error("Could not read selected archive.")
                input.use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count == -1) break
                        out.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                    }
                }
                sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
            }.getOrThrow()

            val displayName = peekMeta?.name?.takeIf { it.isNotBlank() }
                ?: saved.fileName.removeSuffix(".adpkg.zip").removeSuffix(".zip").replace('_', ' ')
            val versionTag = peekMeta?.driverVersion?.takeIf { it.isNotBlank() }
                ?: FeedParsers.extractVersionLabel(displayName, saved.fileName)
            val isWinlator = FeedParsers.isWinlatorLabel("${saved.fileName} $displayName")

            InstalledDriverEntity(
                id = "local::${saved.fileName.lowercase(Locale.US)}",
                displayName = displayName,
                fileName = saved.fileName,
                relativeFolder = saved.relativeFolder,
                documentUri = saved.uriString,
                sizeBytes = saved.sizeBytes,
                sha256 = sha256Hex,
                sourceId = "",
                sourceName = inferredMaintainer,
                maintainer = inferredMaintainer,
                trackKey = FeedParsers.buildTrackKey(inferredMaintainer, saved.fileName, isWinlator),
                versionTag = versionTag,
                archTagsCsv = archTags.joinToString(","),
                driverDescription = peekMeta?.description.orEmpty(),
                libraryName = peekMeta?.libraryName.orEmpty(),
                minApi = peekMeta?.minApi ?: 0,
                isWinlatorBuild = isWinlator,
                isArchived = false,
                installedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun scanVaultFolder(
        treeUriString: String?,
        existingById: Map<String, InstalledDriverEntity>
    ): Result<List<InstalledDriverEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val found = mutableListOf<InstalledDriverEntity>()
            if (isTreeAccessible(treeUriString)) {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString!!))
                    ?: error("Selected vault folder is inaccessible.")
                scanDocumentTree(root, "", found, existingById)
            } else {
                val baseDir = File(context.filesDir, "vault")
                if (baseDir.exists()) {
                    scanLocalDirectory(baseDir, "", found, existingById)
                }
            }
            found
        }
    }

    suspend fun moveDriverFile(
        driver: InstalledDriverEntity,
        treeUriString: String?,
        newRelativeFolder: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (driver.relativeFolder == newRelativeFolder) {
                return@runCatching driver.documentUri to driver.relativeFolder
            }
            val sourceUri = Uri.parse(driver.documentUri)
            val saved = writeDriverFile(treeUriString, newRelativeFolder, driver.fileName) { out ->
                val input = openReadableStream(sourceUri)
                    ?: error("Source file could not be opened.")
                input.use { it.copyTo(out) }
            }.getOrThrow()
            // Remove old file once copy succeeds
            deleteUri(sourceUri)
            saved.uriString to saved.relativeFolder
        }
    }

    suspend fun deleteDriverFile(driver: InstalledDriverEntity): Boolean =
        withContext(Dispatchers.IO) {
            if (driver.documentUri.isBlank()) return@withContext false
            deleteUri(Uri.parse(driver.documentUri))
        }

    fun buildShareIntent(driver: InstalledDriverEntity): Intent? {
        if (driver.documentUri.isBlank()) return null
        val uri = Uri.parse(driver.documentUri)
        if (uri.scheme != "content") return null
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, driver.displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun scanDocumentTree(
        dir: DocumentFile,
        relativePath: String,
        output: MutableList<InstalledDriverEntity>,
        existingById: Map<String, InstalledDriverEntity>,
        depth: Int = 0
    ) {
        if (depth > 3) return
        for (child in dir.listFiles()) {
            val childName = child.name ?: continue
            if (child.isDirectory) {
                val nextPath = if (relativePath.isBlank()) childName else "$relativePath/$childName"
                scanDocumentTree(child, nextPath, output, existingById, depth + 1)
            } else if (child.isFile && FeedParsers.isDriverAsset(childName)) {
                val id = "local::${childName.lowercase(Locale.US)}"
                val existing = existingById[id]
                val isArchived = relativePath.startsWith("_Archive", ignoreCase = true)
                val meta = if (existing != null && existing.driverDescription.isNotBlank()) {
                    null
                } else {
                    try {
                        context.contentResolver.openInputStream(child.uri)?.use {
                            extractAdrenoMetaFromZip(it)
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                output.add(buildScannedEntity(id, childName, relativePath, child.uri.toString(), child.length(), isArchived, meta, existing))
            }
        }
    }

    private fun scanLocalDirectory(
        dir: File,
        relativePath: String,
        output: MutableList<InstalledDriverEntity>,
        existingById: Map<String, InstalledDriverEntity>,
        depth: Int = 0
    ) {
        if (depth > 3) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                val nextPath = if (relativePath.isBlank()) child.name else "$relativePath/${child.name}"
                scanLocalDirectory(child, nextPath, output, existingById, depth + 1)
            } else if (child.isFile && FeedParsers.isDriverAsset(child.name)) {
                val id = "local::${child.name.lowercase(Locale.US)}"
                val existing = existingById[id]
                val isArchived = relativePath.startsWith("_Archive", ignoreCase = true)
                val meta = if (existing != null && existing.driverDescription.isNotBlank()) {
                    null
                } else {
                    runCatching { child.inputStream().use { extractAdrenoMetaFromZip(it) } }.getOrNull()
                }
                output.add(buildScannedEntity(id, child.name, relativePath, Uri.fromFile(child).toString(), child.length(), isArchived, meta, existing))
            }
        }
    }

    private fun buildScannedEntity(
        id: String,
        fileName: String,
        relativeFolder: String,
        uriString: String,
        sizeBytes: Long,
        isArchived: Boolean,
        meta: ParsedZipMeta?,
        existing: InstalledDriverEntity?
    ): InstalledDriverEntity {
        val inferredMaintainer = existing?.maintainer?.takeIf { it.isNotBlank() && it != "Local" }
            ?: inferMaintainer(fileName, meta)
        val displayName = existing?.displayName?.takeIf { it.isNotBlank() }
            ?: meta?.name?.takeIf { it.isNotBlank() }
            ?: fileName.removeSuffix(".adpkg.zip").removeSuffix(".zip").replace('_', ' ')
        val versionTag = existing?.versionTag?.takeIf { it.isNotBlank() }
            ?: meta?.driverVersion?.takeIf { it.isNotBlank() }
            ?: FeedParsers.extractVersionLabel(displayName, fileName)
        val isWinlator = existing?.isWinlatorBuild ?: FeedParsers.isWinlatorLabel("$fileName $displayName")
        val archTags = existing?.archTags?.takeIf { it.isNotEmpty() }
            ?: FeedParsers.extractArchTags("$fileName $displayName ${meta?.description.orEmpty()}")

        return InstalledDriverEntity(
            id = id,
            displayName = displayName,
            fileName = fileName,
            relativeFolder = relativeFolder,
            documentUri = uriString,
            sizeBytes = sizeBytes,
            sha256 = existing?.sha256.orEmpty(),
            sourceId = existing?.sourceId.orEmpty(),
            sourceName = existing?.sourceName?.ifBlank { inferredMaintainer } ?: inferredMaintainer,
            maintainer = inferredMaintainer,
            trackKey = existing?.trackKey?.ifBlank {
                FeedParsers.buildTrackKey(inferredMaintainer, fileName, isWinlator)
            } ?: FeedParsers.buildTrackKey(inferredMaintainer, fileName, isWinlator),
            versionTag = versionTag,
            releaseId = existing?.releaseId.orEmpty(),
            archTagsCsv = archTags.joinToString(","),
            driverDescription = existing?.driverDescription?.ifBlank { meta?.description.orEmpty() }
                ?: meta?.description.orEmpty(),
            libraryName = existing?.libraryName?.ifBlank { meta?.libraryName.orEmpty() }
                ?: meta?.libraryName.orEmpty(),
            minApi = existing?.minApi?.takeIf { it > 0 } ?: (meta?.minApi ?: 0),
            isWinlatorBuild = isWinlator,
            isArchived = isArchived,
            installedAt = existing?.installedAt ?: System.currentTimeMillis(),
            releasePublishedAt = existing?.releasePublishedAt ?: 0L
        )
    }

    private fun extractAdrenoMetaFromZip(inputStream: InputStream): ParsedZipMeta? {
        return try {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory && name.equals("meta.json", ignoreCase = true)) {
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(2048)
                        var total = 0
                        while (true) {
                            val read = zis.read(buf)
                            if (read == -1 || total > 64 * 1024) break
                            out.write(buf, 0, read)
                            total += read
                        }
                        val json = JSONObject(out.toString("UTF-8"))
                        return ParsedZipMeta(
                            name = json.optString("name").takeIf { it.isNotBlank() },
                            description = json.optString("description").takeIf { it.isNotBlank() },
                            author = json.optString("author").takeIf { it.isNotBlank() },
                            packageVersion = json.optInt("packageVersion", 0).takeIf { it > 0 },
                            driverVersion = json.optString("driverVersion").takeIf { it.isNotBlank() },
                            minApi = json.optInt("minApi", 0).takeIf { it > 0 },
                            libraryName = json.optString("libraryName").takeIf { it.isNotBlank() }
                        )
                    }
                    entry = zis.nextEntry
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun inferMaintainer(fileName: String, meta: ParsedZipMeta?): String {
        val hay = "${meta?.author.orEmpty()} ${meta?.name.orEmpty()} $fileName".lowercase(Locale.US)
        return when {
            hay.contains("k11mch1") || hay.contains("kimchi") -> "K11MCH1"
            hay.contains("mrpurple") || hay.contains("purple") -> "MrPurple666"
            hay.contains("stevenmxz") -> "StevenMXZ"
            hay.contains("whitebelyash") -> "whitebelyash"
            hay.contains("winnative") || hay.contains("wn-turnip") -> "WinNative-Emu"
            hay.contains("justcallmejade") -> "JustCallMeJade"
            hay.contains("weab") -> "weab-chan"
            !meta?.author.isNullOrBlank() -> meta!!.author!!.trim().take(24)
            else -> "Community"
        }
    }

    private fun getOrCreateSubfolder(root: DocumentFile, relativeFolder: String): DocumentFile {
        if (relativeFolder.isBlank()) return root
        var current = root
        relativeFolder.split('/').filter { it.isNotBlank() }.forEach { segment ->
            val clean = sanitizeFolderSegment(segment)
            val existing = current.findFile(clean)
            current = if (existing != null && existing.isDirectory) {
                existing
            } else {
                current.createDirectory(clean) ?: error("Could not create subfolder '$clean'.")
            }
        }
        return current
    }

    private fun sanitizeFolderSegment(raw: String): String {
        return raw.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .replace(Regex("""\.{2,}"""), "_")
            .trim('.', '_', '-')
            .ifBlank { "Turnip" }
    }

    private fun openReadableStream(uri: Uri): InputStream? {
        return if (uri.scheme == "file") {
            uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
        } else {
            context.contentResolver.openInputStream(uri)
        }
    }

    private fun deleteUri(uri: Uri): Boolean {
        return try {
            if (uri.scheme == "file") {
                uri.path?.let { File(it).delete() } ?: false
            } else {
                DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
            }
        } catch (_: Exception) {
            false
        }
    }
}
