package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.example.data.CloneAccount
import com.example.data.CloneResourceMetrics
import com.example.data.CloneRuntimeState
import com.example.data.CloneStatus

/**
 * Strictly in-memory preview dataset so users can inspect the multi-clone grid
 * and virtual screen viewer when no real clones are registered on the device.
 * Never persisted to DataStore/Firebase and never triggers Root/TCP calls.
 */
object DemoPreviewClones {
    const val PKG_PREFIX = "sample.clone.slot"

    val accounts: List<CloneAccount> = listOf(
        CloneAccount(
            packageName = "${PKG_PREFIX}1",
            displayLabel = "ตัวอย่าง จอ 1",
            robloxUsername = "Sample_Main01",
            robloxUserId = "100294810",
            placeId = "2753915549",
            enabled = true
        ),
        CloneAccount(
            packageName = "${PKG_PREFIX}2",
            displayLabel = "ตัวอย่าง จอ 2",
            robloxUsername = "Sample_Farm02",
            robloxUserId = "100294825",
            placeId = "2753915549",
            enabled = true
        ),
        CloneAccount(
            packageName = "${PKG_PREFIX}3",
            displayLabel = "ตัวอย่าง จอ 3",
            robloxUsername = "Sample_Alt03",
            robloxUserId = "100294839",
            placeId = "4442272183",
            enabled = true
        ),
        CloneAccount(
            packageName = "${PKG_PREFIX}4",
            displayLabel = "ตัวอย่าง จอ 4",
            robloxUsername = "Sample_Idle04",
            robloxUserId = "100294852",
            placeId = "2753915549",
            enabled = true
        )
    )

    val virtualDisplayIds: Map<String, Int> = mapOf(
        "${PKG_PREFIX}1" to 1,
        "${PKG_PREFIX}2" to 2,
        "${PKG_PREFIX}3" to 3,
        "${PKG_PREFIX}4" to 4
    )

    val metrics: Map<String, CloneResourceMetrics> = mapOf(
        "${PKG_PREFIX}1" to CloneResourceMetrics(
            packageName = "${PKG_PREFIX}1",
            pid = 14210,
            cpuPercent = 11.4f,
            ramMb = 412
        ),
        "${PKG_PREFIX}2" to CloneResourceMetrics(
            packageName = "${PKG_PREFIX}2",
            pid = 14388,
            cpuPercent = 18.2f,
            ramMb = 368
        ),
        "${PKG_PREFIX}3" to CloneResourceMetrics(
            packageName = "${PKG_PREFIX}3",
            pid = 14502,
            cpuPercent = 4.1f,
            ramMb = 285
        ),
        "${PKG_PREFIX}4" to CloneResourceMetrics(
            packageName = "${PKG_PREFIX}4",
            pid = null,
            cpuPercent = 0.0f,
            ramMb = null
        )
    )

    fun runtimeStates(nowMs: Long): Map<String, CloneRuntimeState> = mapOf(
        "${PKG_PREFIX}1" to CloneRuntimeState(
            packageName = "${PKG_PREFIX}1",
            status = CloneStatus.IN_GAME,
            onlineUsername = "Sample_Main01",
            onlineUserId = "100294810",
            activePlaceId = "2753915549",
            lastHeartbeatMs = nowMs - 6_000L,
            lastLaunchMs = nowMs - 140_000L,
            processRunning = true
        ),
        "${PKG_PREFIX}2" to CloneRuntimeState(
            packageName = "${PKG_PREFIX}2",
            status = CloneStatus.WAITING,
            onlineUsername = "Sample_Farm02",
            onlineUserId = "100294825",
            activePlaceId = "2753915549",
            lastHeartbeatMs = 0L,
            lastLaunchMs = nowMs - 18_000L,
            processRunning = true
        ),
        "${PKG_PREFIX}3" to CloneRuntimeState(
            packageName = "${PKG_PREFIX}3",
            status = CloneStatus.NEED_VERIFY,
            onlineUsername = "Sample_Alt03",
            onlineUserId = "100294839",
            activePlaceId = "4442272183",
            lastHeartbeatMs = nowMs - 42_000L,
            lastLaunchMs = nowMs - 95_000L,
            processRunning = true
        ),
        "${PKG_PREFIX}4" to CloneRuntimeState(
            packageName = "${PKG_PREFIX}4",
            status = CloneStatus.DISCONNECTED,
            onlineUsername = "Sample_Idle04",
            onlineUserId = "100294852",
            activePlaceId = "2753915549",
            lastHeartbeatMs = nowMs - 125_000L,
            lastLaunchMs = nowMs - 210_000L,
            processRunning = false
        )
    )

    fun isDemoPackage(packageName: String): Boolean = packageName.startsWith(PKG_PREFIX)
}

@Composable
fun rememberDemoThumbnails(): Map<String, Bitmap> {
    val bitmaps = remember {
        mapOf(
            "${DemoPreviewClones.PKG_PREFIX}1" to renderDemoFrame(
                slotLabel = "D1",
                statusLabel = "IN GAME",
                accentHex = 0xFF4ADE80.toInt(),
                topSkyHex = 0xFF1A3A4A.toInt(),
                bottomGroundHex = 0xFF1D4032.toInt(),
                subtitle = "LOW GFX • 15 FPS"
            ),
            "${DemoPreviewClones.PKG_PREFIX}2" to renderDemoFrame(
                slotLabel = "D2",
                statusLabel = "LOADING...",
                accentHex = 0xFFFACC15.toInt(),
                topSkyHex = 0xFF2B2214.toInt(),
                bottomGroundHex = 0xFF1C140E.toInt(),
                subtitle = "JOINING SERVER"
            ),
            "${DemoPreviewClones.PKG_PREFIX}3" to renderDemoFrame(
                slotLabel = "D3",
                statusLabel = "VERIFY",
                accentHex = 0xFFFB7185.toInt(),
                topSkyHex = 0xFF36171E.toInt(),
                bottomGroundHex = 0xFF1F1014.toInt(),
                subtitle = "NEED ACTION"
            ),
            "${DemoPreviewClones.PKG_PREFIX}4" to renderDemoFrame(
                slotLabel = "D4",
                statusLabel = "OFFLINE",
                accentHex = 0xFF9E8A7E.toInt(),
                topSkyHex = 0xFF1A1412.toInt(),
                bottomGroundHex = 0xFF0E0A08.toInt(),
                subtitle = "NO SIGNAL"
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            bitmaps.values.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }
    return bitmaps
}

private fun renderDemoFrame(
    slotLabel: String,
    statusLabel: String,
    accentHex: Int,
    topSkyHex: Int,
    bottomGroundHex: Int,
    subtitle: String
): Bitmap {
    val width = 320
    val height = 200
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // 1) Stylized background gradient simulating a low-graphics virtual game viewport
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            topSkyHex, bottomGroundHex, Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    // 2) Subtle horizon grid lines so it clearly reads as a virtual screen canvas
    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x22FFF8E7
        strokeWidth = 1f
    }
    val horizonY = height * 0.56f
    canvas.drawLine(0f, horizonY, width.toFloat(), horizonY, gridPaint)
    for (i in 1..3) {
        val y = horizonY + (height - horizonY) * (i / 4f)
        canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
    }
    for (x in 0..width step 40) {
        val topX = width / 2f + (x - width / 2f) * 0.35f
        canvas.drawLine(topX, horizonY, x.toFloat(), height.toFloat(), gridPaint)
    }

    // 3) Minimalist blocky silhouette (avatar/island placeholder)
    val islandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2E000000
    }
    canvas.drawRoundRect(RectF(86f, 92f, 234f, 134f), 10f, 10f, islandPaint)
    val pillarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (accentHex and 0x00FFFFFF) or 0x33000000
    }
    canvas.drawRoundRect(RectF(146f, 70f, 174f, 104f), 6f, 6f, pillarPaint)
    canvas.drawCircle(160f, 60f, 9f, pillarPaint)

    // 4) Corner mini HUD bars mimicking a game overlay
    val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55000000
    }
    canvas.drawRoundRect(RectF(12f, 12f, 76f, 34f), 8f, 8f, hudPaint)
    canvas.drawRoundRect(RectF(width - 96f, 12f, width - 12f, 34f), 8f, 8f, hudPaint)

    val slotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentHex
        textSize = 14f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    canvas.drawText(slotLabel, 22f, 28f, slotPaint)

    val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFF8E7.toInt()
        textSize = 11f
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    canvas.drawText(statusLabel, width - 20f, 27f, statusPaint)

    // 5) Prominent center watermark so it can never be mistaken for a live screenshot
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x8A160D09.toInt()
    }
    canvas.drawRoundRect(RectF(56f, 142f, width - 56f, 184f), 12f, 12f, badgePaint)
    val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = (accentHex and 0x00FFFFFF) or 0x88000000.toInt()
    }
    canvas.drawRoundRect(RectF(56f, 142f, width - 56f, 184f), 12f, 12f, badgeBorder)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFF8E7.toInt()
        textSize = 13f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("ตัวอย่างจอโคลน", width / 2f, 161f, titlePaint)

    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentHex
        textSize = 10f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    canvas.drawText(subtitle, width / 2f, 176f, subPaint)

    return bmp
}
