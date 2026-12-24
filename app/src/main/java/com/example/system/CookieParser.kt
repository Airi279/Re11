package com.example.system

data class ParsedCookieEntry(
    val username: String,
    val cookie: String,
    val rawLineNumber: Int
)

data class CookieParseReport(
    val entries: List<ParsedCookieEntry>,
    val invalidLinesCount: Int,
    val totalNonEmptyLines: Int
) {
    val validCount: Int get() = entries.size
}

/**
 * Pure local parser that extracts Roblox .ROBLOSECURITY cookies from messy bulk lists:
 * - username:password:_|WARNING:-DO-NOT-SHARE-THIS...items.|_PAYLOAD
 * - username:_|WARNING:-DO-NOT-SHARE-THIS...items.|_PAYLOAD
 * - .ROBLOSECURITY=_|WARNING:-DO-NOT-SHARE-THIS...items.|_PAYLOAD
 * - semicolon / comma / tab / space separated strings
 * - plain cookie-only lines
 *
 * Strips passwords completely and preserves the internal `|_` inside Roblox cookies.
 * Strictly local — never logs or sends anything outside the device.
 */
object CookieParser {

    // Preserves `|` inside `_|WARNING:-DO-NOT-SHARE-THIS...items.|_PAYLOAD`
    private val WARNING_COOKIE_REGEX = Regex("""(_\|WARNING:-DO-NOT-SHARE-THIS[^\s"',;]+)""")
    private val GENERIC_COOKIE_KEY_REGEX = Regex("""(?i)\.ROBLOSECURITY\s*=\s*([^\s"',;]+)""")

    fun parseBulkText(rawText: String): CookieParseReport {
        val lines = rawText.lines()
        val parsed = mutableListOf<ParsedCookieEntry>()
        var nonEmpty = 0
        var invalid = 0

        lines.forEachIndexed { index, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachIndexed
            nonEmpty++

            val cookieMatch = extractPureCookie(line)
            if (cookieMatch == null || cookieMatch.length < 20) {
                invalid++
                return@forEachIndexed
            }

            val username = extractPossibleUsername(line, cookieMatch)
            parsed.add(
                ParsedCookieEntry(
                    username = username,
                    cookie = cookieMatch,
                    rawLineNumber = index + 1
                )
            )
        }

        // Remove duplicate identical cookies while keeping first appearance order
        val unique = parsed.distinctBy { it.cookie }
        return CookieParseReport(
            entries = unique,
            invalidLinesCount = invalid,
            totalNonEmptyLines = nonEmpty
        )
    }

    private fun extractPureCookie(line: String): String? {
        // 1. Standard Roblox warning prefix (handles user:pass:cookie and preserves `|_`)
        WARNING_COOKIE_REGEX.find(line)?.groupValues?.getOrNull(1)?.let { match ->
            return match.trim().trimEnd(':')
        }

        // 2. Explicit .ROBLOSECURITY=<value>
        GENERIC_COOKIE_KEY_REGEX.find(line)?.groupValues?.getOrNull(1)?.let { match ->
            return match.trim().trimEnd(':')
        }

        // 3. Fallback: colon/semicolon/tab/comma separated tokens — pick longest token
        val tokens = line.split(':', '\t', ';', ',')
            .map { it.trim().removePrefix(".ROBLOSECURITY=").trim() }
            .filter { it.isNotEmpty() }

        val candidate = tokens.maxByOrNull { it.length } ?: return null
        return if (candidate.length >= 40 && !candidate.contains(' ')) candidate else null
    }

    private fun extractPossibleUsername(line: String, extractedCookie: String): String {
        val cookieStart = line.indexOf(extractedCookie)
        if (cookieStart <= 0) return ""
        val prefix = line.substring(0, cookieStart)
            .replace(Regex("(?i)\\.ROBLOSECURITY\\s*=\\s*$"), "")
            .trimEnd(':', '|', ',', ';', ' ', '\t')

        if (prefix.isBlank()) return ""
        // Format is typically "username:password" or "username" -> ALWAYS take first segment only (never password!)
        val firstSegment = prefix.split(':', '|', ',', ';', '\t')
            .firstOrNull()
            ?.trim()
            .orEmpty()

        return if (firstSegment.length in 2..40 && firstSegment.all { it.isLetterOrDigit() || it == '_' || it == '.' }) {
            firstSegment
        } else ""
    }

    fun formatCleanCookies(entries: List<ParsedCookieEntry>, includeUsername: Boolean = false): String {
        return entries.joinToString("\n") { entry ->
            if (includeUsername && entry.username.isNotBlank()) {
                "${entry.username}:${entry.cookie}"
            } else {
                entry.cookie
            }
        }
    }

    /**
     * Parses `id:password:cookie`, `id:cookie`, or raw `cookie` lines into VaultAccountEntry items
     * while preserving internal `|_` sequences inside `.ROBLOSECURITY` cookies.
     */
    fun parseVaultEntries(
        rawText: String,
        defaultCategory: com.example.data.VaultCategory = com.example.data.VaultCategory.READY
    ): List<com.example.data.VaultAccountEntry> {
        val now = System.currentTimeMillis()
        val parsed = mutableListOf<com.example.data.VaultAccountEntry>()

        rawText.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            val cookieMatch = extractPureCookie(line)
            if (cookieMatch == null || cookieMatch.length < 20) return@forEach

            val cookieStart = line.indexOf(cookieMatch)
            var username = ""
            var password = ""

            if (cookieStart > 0) {
                val prefix = line.substring(0, cookieStart)
                    .replace(Regex("(?i)\\.ROBLOSECURITY\\s*=\\s*$"), "")
                    .trimEnd(':', '|', ',', ';', ' ', '\t')

                val parts = prefix.split(':')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                if (parts.size >= 2) {
                    username = parts[0].take(64)
                    password = parts.drop(1).joinToString(":").take(128)
                } else if (parts.size == 1) {
                    val only = parts[0]
                    if (only.length in 2..64 && !only.contains(' ')) {
                        username = only
                    }
                }
            }

            val idBase = if (username.isNotBlank()) {
                username.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
            } else {
                "acc"
            }
            val uniqueId = "${idBase}_${java.util.UUID.randomUUID().toString().replace("-", "").take(8)}"

            parsed.add(
                com.example.data.VaultAccountEntry(
                    id = uniqueId,
                    username = username,
                    password = password,
                    cookie = cookieMatch,
                    category = defaultCategory,
                    updatedAtMs = now
                )
            )
        }

        return parsed.distinctBy { it.cookie }
    }
}
