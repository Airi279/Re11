package com.example.system

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class CookieValidity {
    VALID,
    INVALID_OR_LOCKED,
    UNKNOWN
}

data class CookieValidationResult(
    val validity: CookieValidity,
    val username: String = "",
    val userId: String = "",
    val reason: String = "",
    val cookieMissing: Boolean = false,
    val isPermanentInvalid: Boolean = false,
    val checkedAtMs: Long = System.currentTimeMillis()
)

/**
 * Validates `.ROBLOSECURITY` cookies against Roblox's authenticated user endpoint
 * with per-package caching and cooldowns so the Watchdog does not spam `su` SQLite
 * copies or HTTP requests on every 10-second tick.
 */
object CookieValidator {

    private const val AUTH_ENDPOINT = "https://users.roblox.com/v1/users/authenticated"
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000

    private const val DEFAULT_DB_CACHE_TTL_MS = 30_000L
    private const val VALID_TTL_MS = 60_000L
    private const val INVALID_TTL_MS = 45_000L
    private const val UNKNOWN_TTL_MS = 30_000L

    private data class CachedCookieRead(
        val cookie: String?,
        val readAtMs: Long
    )

    private data class CachedValidation(
        val cookieDigest: String,
        val result: CookieValidationResult,
        val expiresAtMs: Long
    )

    private val dbCookieCache = ConcurrentHashMap<String, CachedCookieRead>()
    private val validationCache = ConcurrentHashMap<String, CachedValidation>()
    private val consecutive401Counts = ConcurrentHashMap<String, Int>()

    private val invalidBodyPatterns = listOf(
        Regex("""\bmoderated\b"""),
        Regex("""\bbanned\b"""),
        Regex("""\bban\b"""),
        Regex("""\blocked\b"""),
        Regex("""\bsuspended\b"""),
        Regex("""\bchallenge\b"""),
        Regex("""\btwo-step\b"""),
        Regex("""\b2-step\b"""),
        Regex("""\bcaptcha\b"""),
        Regex("""\binvalid cookie\b"""),
        Regex("""\baccount has been\b""")
    )

    private val challengeBodyPatterns = listOf(
        Regex("""\bchallenge\b"""),
        Regex("""\bcaptcha\b"""),
        Regex("""\btwo-step\b"""),
        Regex("""\b2-step\b"""),
        Regex("""\bverification required\b"""),
        Regex("""\bverify your account\b""")
    )

    private val bannedBodyPatterns = listOf(
        Regex("""\bmoderated\b"""),
        Regex("""\bbanned\b"""),
        Regex("""\bban\b"""),
        Regex("""\bsuspended\b"""),
        Regex("""\baccount has been\b""")
    )

    fun invalidate(packageName: String) {
        if (packageName.isBlank()) return
        dbCookieCache.remove(packageName)
        validationCache.remove(packageName)
        consecutive401Counts.remove(packageName)
    }

    fun invalidateAll() {
        dbCookieCache.clear()
        validationCache.clear()
        consecutive401Counts.clear()
    }

    /**
     * Reads `.ROBLOSECURITY` from the clone's SQLite DB via Root with a cooldown cache
     * so repeated Watchdog/Sync ticks avoid excessive `su` copies.
     */
    suspend fun getCachedCookie(
        context: Context,
        packageName: String,
        maxAgeMs: Long = DEFAULT_DB_CACHE_TTL_MS
    ): String? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = dbCookieCache[packageName]
        if (cached != null && (now - cached.readAtMs) < maxAgeMs) {
            return@withContext cached.cookie
        }
        val extracted = RootHelper.extractRobloSecurityCookie(context, packageName)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        dbCookieCache[packageName] = CachedCookieRead(cookie = extracted, readAtMs = now)
        extracted
    }

    /**
     * Combined helper: reads cached cookie from the clone and validates it against Roblox.
     * Distinguishes missing cookie (`cookieMissing = true`) from revoked/locked (`INVALID_OR_LOCKED`),
     * healthy (`VALID`), and transient network/rate-limit errors (`UNKNOWN`).
     */
    suspend fun checkPackage(
        context: Context,
        packageName: String,
        dbCacheMaxAgeMs: Long = DEFAULT_DB_CACHE_TTL_MS,
        forceRefresh: Boolean = false
    ): CookieValidationResult {
        if (forceRefresh) {
            invalidate(packageName)
        }
        val cookie = getCachedCookie(context, packageName, dbCacheMaxAgeMs)
        if (cookie.isNullOrBlank()) {
            return CookieValidationResult(
                validity = CookieValidity.INVALID_OR_LOCKED,
                reason = "ไม่พบคุกกี้ .ROBLOSECURITY ในฐานข้อมูลแอปโคลน",
                cookieMissing = true
            )
        }
        return validate(packageName = packageName, rawCookie = cookie, forceRefresh = forceRefresh)
    }

    suspend fun validate(
        packageName: String,
        rawCookie: String,
        forceRefresh: Boolean = false
    ): CookieValidationResult = withContext(Dispatchers.IO) {
        val cleaned = rawCookie.trim().removePrefix(".ROBLOSECURITY=").trim()
        if (cleaned.isBlank()) {
            return@withContext CookieValidationResult(
                validity = CookieValidity.INVALID_OR_LOCKED,
                reason = "ค่าคุกกี้ .ROBLOSECURITY ว่างเปล่า",
                cookieMissing = true
            )
        }

        val now = System.currentTimeMillis()
        val digest = sha256Short(cleaned)
        if (!forceRefresh) {
            val cached = validationCache[packageName]
            if (cached != null && cached.cookieDigest == digest && now < cached.expiresAtMs) {
                return@withContext cached.result
            }
        }

        val result = queryRobloxAuthenticated(cleaned).let { raw ->
            if (raw.validity == CookieValidity.INVALID_OR_LOCKED && raw.reason.startsWith("HTTP 401:")) {
                val count = (consecutive401Counts[packageName] ?: 0) + 1
                consecutive401Counts[packageName] = count
                if (count < 2) {
                    CookieValidationResult(
                        validity = CookieValidity.UNKNOWN,
                        reason = "HTTP 401 (ครั้งที่ $count/2) — รอยืนยันซ้ำก่อนตีเป็นคุกกี้เสีย"
                    )
                } else {
                    raw
                }
            } else {
                consecutive401Counts.remove(packageName)
                raw
            }
        }
        val ttlMs = when (result.validity) {
            CookieValidity.VALID -> VALID_TTL_MS
            CookieValidity.INVALID_OR_LOCKED -> INVALID_TTL_MS
            CookieValidity.UNKNOWN -> UNKNOWN_TTL_MS
        }
        validationCache[packageName] = CachedValidation(
            cookieDigest = digest,
            result = result,
            expiresAtMs = System.currentTimeMillis() + ttlMs
        )
        result
    }

    private fun queryRobloxAuthenticated(cookie: String): CookieValidationResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(AUTH_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                setRequestProperty("Cookie", ".ROBLOSECURITY=$cookie")
            }

            val code = conn.responseCode
            val hasChallengeHeader = !conn.getHeaderField("rblx-challenge-id").isNullOrBlank() ||
                !conn.getHeaderField("rblx-challenge-type").isNullOrBlank()

            when (code) {
                HttpURLConnection.HTTP_OK -> {
                    val body = readStreamSafe(conn.inputStream)
                    val obj = runCatching { JSONObject(body) }.getOrNull()
                    val userId = obj?.optLong("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
                    val username = obj?.optString("name", "").orEmpty().trim()
                    if (userId.isNotEmpty() || username.isNotEmpty()) {
                        CookieValidationResult(
                            validity = CookieValidity.VALID,
                            username = username,
                            userId = userId,
                            reason = "HTTP 200: คุกกี้ใช้งานได้ปกติ (${username.ifBlank { userId }})"
                        )
                    } else {
                        CookieValidationResult(
                            validity = CookieValidity.UNKNOWN,
                            reason = "HTTP 200 แต่รูปแบบข้อมูลตอบกลับไม่สมบูรณ์"
                        )
                    }
                }

                HttpURLConnection.HTTP_UNAUTHORIZED -> {
                    CookieValidationResult(
                        validity = CookieValidity.INVALID_OR_LOCKED,
                        reason = "HTTP 401: คุกกี้เสีย/หมดอายุ/หลุดล็อกอิน/โดนเปลี่ยนรหัส",
                        isPermanentInvalid = true
                    )
                }

                HttpURLConnection.HTTP_FORBIDDEN -> {
                    val body = readStreamSafe(conn.errorStream ?: conn.inputStream)
                    val lower = body.lowercase()
                    val isChallengeOrVerify = hasChallengeHeader ||
                        challengeBodyPatterns.any { it.containsMatchIn(lower) }
                    val isBannedOrModerated = bannedBodyPatterns.any { it.containsMatchIn(lower) }
                    val isModerationOrChallenge = isChallengeOrVerify ||
                        isBannedOrModerated ||
                        invalidBodyPatterns.any { it.containsMatchIn(lower) }
                    if (isModerationOrChallenge) {
                        val isPermanent = isBannedOrModerated && !isChallengeOrVerify
                        val detail = when {
                            hasChallengeHeader || lower.contains("challenge") || lower.contains("captcha") ||
                                lower.contains("verification required") || lower.contains("verify your account") ->
                                "ติด Challenge/ยืนยันตัวตน"
                            lower.contains("two-step") || lower.contains("2-step") ->
                                "ติด 2-Step Verification"
                            isBannedOrModerated ->
                                "บัญชีโดนแบน/ระงับ/Moderation"
                            else ->
                                "บัญชีอาจโดนล็อก/ตรวจสอบสิทธิ์"
                        }
                        CookieValidationResult(
                            validity = CookieValidity.INVALID_OR_LOCKED,
                            reason = "HTTP 403: $detail",
                            isPermanentInvalid = isPermanent
                        )
                    } else {
                        CookieValidationResult(
                            validity = CookieValidity.UNKNOWN,
                            reason = "HTTP 403: ยืนยันสถานะคุกกี้ไม่ได้ชัดเจน (พักไว้ไม่สลับ)"
                        )
                    }
                }

                429 -> {
                    CookieValidationResult(
                        validity = CookieValidity.UNKNOWN,
                        reason = "HTTP 429: Roblox จำกัดความถี่ชั่วคราว (พักไว้ไม่สลับ)"
                    )
                }

                else -> {
                    CookieValidationResult(
                        validity = CookieValidity.UNKNOWN,
                        reason = "HTTP $code: ตรวจสอบคุกกี้ไม่สำเร็จชั่วคราว (พักไว้ไม่สลับ)"
                    )
                }
            }
        } catch (e: Exception) {
            CookieValidationResult(
                validity = CookieValidity.UNKNOWN,
                reason = "เครือข่ายขัดข้องระหว่างเช็กคุกกี้: ${e.message ?: "timeout"} (พักไว้ไม่สลับ)"
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun readStreamSafe(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return runCatching {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder()
                val buffer = CharArray(512)
                var total = 0
                while (total < 4096) {
                    val read = reader.read(buffer)
                    if (read <= 0) break
                    sb.append(buffer, 0, read)
                    total += read
                }
                sb.toString()
            }
        }.getOrDefault("")
    }

    private fun sha256Short(value: String): String {
        return runCatching {
            val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            bytes.take(8).joinToString("") { "%02x".format(it) }
        }.getOrElse { "${value.length}:${value.hashCode()}" }
    }
}
