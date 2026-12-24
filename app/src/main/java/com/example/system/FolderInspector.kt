package com.example.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class FolderEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val isTextPreviewable: Boolean
)

data class FolderListingResult(
    val path: String,
    val entries: List<FolderEntry>,
    val error: String? = null
)

object FolderInspector {

    private const val STORAGE_ROOT = "/storage/emulated/0"
    private const val DATA_MEDIA_ROOT = "/data/media/0"
    private const val MAX_PREVIEW_BYTES = 64 * 1024

    private val TEXT_EXTENSIONS = setOf(
        "lua", "luau", "txt", "json", "xml", "cfg", "ini", "conf",
        "log", "md", "yaml", "yml", "properties", "csv", "js", "html"
    )

    private val BLOCKED_BINARY_EXTENSIONS = setOf(
        "apk", "so", "dex", "odex", "vdex", "jar", "zip", "tar", "gz",
        "db", "sqlite", "png", "jpg", "jpeg", "webp", "gif", "mp3", "mp4",
        "ogg", "wav", "ttf", "otf", "bin", "dat", "pak", "obb"
    )

    fun normalizeAndValidatePath(rawPath: String): String? {
        val trimmed = rawPath.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val normalized = when {
            trimmed == DATA_MEDIA_ROOT -> STORAGE_ROOT
            trimmed.startsWith("$DATA_MEDIA_ROOT/") ->
                "$STORAGE_ROOT/" + trimmed.removePrefix("$DATA_MEDIA_ROOT/")
            else -> trimmed
        }
        if (normalized.contains("..")) return null
        if (normalized != STORAGE_ROOT && !normalized.startsWith("$STORAGE_ROOT/")) return null
        return normalized
    }

    fun parentPathOf(path: String): String? {
        val normalized = normalizeAndValidatePath(path) ?: return null
        if (normalized == STORAGE_ROOT) return null
        val parent = File(normalized).parent ?: return null
        return normalizeAndValidatePath(parent)
    }

    fun isTextFileName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in BLOCKED_BINARY_EXTENSIONS) return false
        return ext in TEXT_EXTENSIONS
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0L) return "-"
        return when {
            bytes < 1024L -> "${bytes} B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun shQuote(value: String): String = "'${value.replace("'", "'\"'\"'")}'"

    private fun toDataMediaMirror(path: String): String? {
        return when {
            path == STORAGE_ROOT -> DATA_MEDIA_ROOT
            path.startsWith("$STORAGE_ROOT/") ->
                "$DATA_MEDIA_ROOT/" + path.removePrefix("$STORAGE_ROOT/")
            else -> null
        }
    }

    suspend fun listDirectory(rawPath: String): FolderListingResult = withContext(Dispatchers.IO) {
        val path = normalizeAndValidatePath(rawPath)
            ?: return@withContext FolderListingResult(
                path = rawPath,
                entries = emptyList(),
                error = "กรุณาใส่พาธที่ขึ้นต้นด้วย /storage/emulated/0/"
            )

        // 1) Try direct File API first
        val directResult = runCatching {
            val dir = File(path)
            if (dir.exists() && dir.isDirectory) {
                val children = dir.listFiles() ?: return@runCatching null
                children.map { child ->
                    val isDir = child.isDirectory
                    FolderEntry(
                        name = child.name,
                        path = "$path/${child.name}",
                        isDirectory = isDir,
                        sizeBytes = if (isDir) -1L else child.length(),
                        isTextPreviewable = !isDir && isTextFileName(child.name)
                    )
                }.sortedWith(compareByDescending<FolderEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            } else null
        }.getOrNull()

        if (directResult != null) {
            return@withContext FolderListingResult(path = path, entries = directResult)
        }

        // 2) Fallback via Root (required for /storage/emulated/0/Android/data/... on Android 11+)
        val candidates = listOfNotNull(path, toDataMediaMirror(path))
        for (dir in candidates) {
            val qDir = shQuote(dir)
            val cmd = listOf(
                "[ -d $qDir ] || exit 2",
                "for item in $qDir/* $qDir/.*; do",
                "  base=\$(basename \"\$item\")",
                "  [ \"\$base\" = \".\" ] || [ \"\$base\" = \"..\" ] || [ \"\$base\" = \"*\" ] || [ \"\$base\" = \".*\" ] && continue",
                "  [ -e \"\$item\" ] || continue",
                "  if [ -d \"\$item\" ]; then",
                "    printf 'D\\t-1\\t%s\\n' \"\$base\"",
                "  else",
                "    sz=\$(stat -c '%s' \"\$item\" 2>/dev/null || wc -c < \"\$item\" 2>/dev/null || echo 0)",
                "    printf 'F\\t%s\\t%s\\n' \"\$sz\" \"\$base\"",
                "  fi",
                "done 2>/dev/null | head -n 300"
            ).joinToString("\n")

            val res = RootHelper.runSuCommand(cmd, timeoutSec = 8L)
            if (res.exitCode == 0) {
                val parsed = res.output.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .mapNotNull { line ->
                        val parts = line.split('\t', limit = 3)
                        if (parts.size < 3) return@mapNotNull null
                        val isDir = parts[0] == "D"
                        val size = parts[1].trim().toLongOrNull() ?: if (isDir) -1L else 0L
                        val name = parts[2]
                        if (name.isBlank() || name == "." || name == "..") return@mapNotNull null
                        FolderEntry(
                            name = name,
                            path = "$path/$name",
                            isDirectory = isDir,
                            sizeBytes = size,
                            isTextPreviewable = !isDir && isTextFileName(name)
                        )
                    }
                    .sortedWith(compareByDescending<FolderEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
                    .toList()
                return@withContext FolderListingResult(path = path, entries = parsed)
            }
        }

        FolderListingResult(
            path = path,
            entries = emptyList(),
            error = "เปิดโฟลเดอร์ไม่สำเร็จ (ไม่พบโฟลเดอร์ หรือต้องใช้สิทธิ์ Root/ไฟล์ทั้งหมด)"
        )
    }

    suspend fun readTextPreview(rawPath: String): Result<String> = withContext(Dispatchers.IO) {
        val path = normalizeAndValidatePath(rawPath)
            ?: return@withContext Result.failure(IllegalArgumentException("พาธไฟล์ไม่ถูกต้อง"))
        val name = path.substringAfterLast('/')
        if (!isTextFileName(name)) {
            return@withContext Result.failure(
                IllegalArgumentException("รองรับเปิดดูเฉพาะไฟล์ข้อความ/สคริปต์/ตั้งค่าเท่านั้น (ไม่เปิดไฟล์ไบนารี)")
            )
        }

        // Direct read first
        val direct = runCatching {
            val f = File(path)
            if (f.exists() && f.isFile && f.canRead()) {
                val bytes = f.inputStream().use { it.readNBytesCompat(MAX_PREVIEW_BYTES) }
                val text = bytes.toString(Charsets.UTF_8)
                if (f.length() > MAX_PREVIEW_BYTES) "$text\n\n...(ตัดข้อความไว้ที่ 64 KB แรก)" else text
            } else null
        }.getOrNull()
        if (direct != null) return@withContext Result.success(direct)

        // Fallback via Root
        val candidates = listOfNotNull(path, toDataMediaMirror(path))
        for (filePath in candidates) {
            val qFile = shQuote(filePath)
            val res = RootHelper.runSuCommand(
                "[ -f $qFile ] && head -c $MAX_PREVIEW_BYTES $qFile 2>/dev/null",
                timeoutSec = 6L
            )
            if (res.exitCode == 0) {
                return@withContext Result.success(
                    res.output.ifBlank { "(ไฟล์ว่าง)" }
                )
            }
        }
        Result.failure(IllegalStateException("ไม่สามารถอ่านไฟล์นี้ได้"))
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val buffer = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
        var remaining = limit
        while (remaining > 0) {
            val read = read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    /**
     * Generates a lightweight plain-text directory tree summary (skipping noisy cache dirs)
     * so the user can copy & paste it into chat without uploading a 100MB folder.
     */
    suspend fun buildTreeReport(
        rawPath: String,
        maxDepth: Int = 3,
        maxEntries: Int = 180
    ): String = withContext(Dispatchers.IO) {
        val path = normalizeAndValidatePath(rawPath) ?: return@withContext "พาธไม่ถูกต้อง: $rawPath"
        val candidates = listOfNotNull(path, toDataMediaMirror(path))

        for (root in candidates) {
            val qRoot = shQuote(root)
            val findCmd = "find $qRoot -maxdepth $maxDepth " +
                "\\( -iname 'cache' -o -iname 'code_cache' -o -iname 'http' -o -iname 'content' -o -iname 'thumbnails' -o -iname 'shaders' -o -iname 'textures' \\) -prune -o " +
                "-print 2>/dev/null | head -n $maxEntries"
            val res = RootHelper.runSuCommand(findCmd, timeoutSec = 8L)
            if (res.output.isNotBlank()) {
                val lines = res.output.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { full ->
                        when {
                            full == root -> "."
                            full.startsWith("$root/") -> full.removePrefix("$root/")
                            else -> full
                        }
                    }
                    .toList()
                return@withContext buildString {
                    appendLine("Folder Report: $path")
                    appendLine("Items shown: ${lines.size} (max depth $maxDepth)")
                    appendLine("---")
                    lines.forEach { appendLine(it) }
                }.trimEnd()
            }
        }

        // Pure File API fallback if Root isn't available
        val rootDir = File(path)
        if (!rootDir.exists() || !rootDir.isDirectory) {
            return@withContext "ไม่พบโฟลเดอร์: $path"
        }
        val items = mutableListOf<String>()
        fun walk(dir: File, depth: Int, prefix: String) {
            if (depth > maxDepth || items.size >= maxEntries) return
            val children = dir.listFiles()?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name })
                ?: return
            for (child in children) {
                if (items.size >= maxEntries) break
                val rel = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                if (child.isDirectory) {
                    val lower = child.name.lowercase(Locale.ROOT)
                    items.add("$rel/")
                    if (lower !in setOf("cache", "code_cache", "http", "content", "thumbnails")) {
                        walk(child, depth + 1, rel)
                    }
                } else {
                    items.add("$rel (${formatSize(child.length())})")
                }
            }
        }
        walk(rootDir, 1, "")
        buildString {
            appendLine("Folder Report: $path")
            appendLine("Items shown: ${items.size} (max depth $maxDepth)")
            appendLine("---")
            items.forEach { appendLine(it) }
        }.trimEnd()
    }
}
