package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class WhiteScreenAnalysis(
    val whitePixelPercent: Int,
    val isWhiteScreen: Boolean
)

class ContainerIsolationManager(context: Context) {
    private val clonesRootDir = File(context.applicationContext.filesDir, "clones").apply {
        mkdirs()
    }

    fun getCloneDir(cloneId: String): File {
        val safeId = cloneId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(clonesRootDir, safeId).apply { mkdirs() }
    }

    fun getThumbnailFile(cloneId: String): File = File(getCloneDir(cloneId), "thumbnail.jpg")

    suspend fun saveThumbnail(cloneId: String, bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        runCatching {
            val file = getThumbnailFile(cloneId)
            val scaled = Bitmap.createScaledBitmap(bitmap, 400, 300, true)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            if (scaled != bitmap) scaled.recycle()
            file.absolutePath
        }.getOrNull()
    }

    /**
     * Real pixel luminance analysis across a 16x16 sampling grid.
     * Detects pure-white blank frames caused by stalled WebView compositors or crashed SPAs.
     */
    fun analyzeWhiteScreen(bitmap: Bitmap, thresholdPct: Int): WhiteScreenAnalysis {
        if (bitmap.width <= 0 || bitmap.height <= 0) {
            return WhiteScreenAnalysis(whitePixelPercent = 0, isWhiteScreen = false)
        }
        val grid = 16
        var whiteCount = 0
        var total = 0
        for (gx in 0 until grid) {
            val x = ((gx + 0.5f) / grid * (bitmap.width - 1)).toInt().coerceIn(0, bitmap.width - 1)
            for (gy in 0 until grid) {
                val y = ((gy + 0.5f) / grid * (bitmap.height - 1)).toInt().coerceIn(0, bitmap.height - 1)
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                if (r >= 240 && g >= 240 && b >= 240) {
                    whiteCount++
                }
                total++
            }
        }
        val pct = if (total > 0) (whiteCount * 100) / total else 0
        return WhiteScreenAnalysis(
            whitePixelPercent = pct,
            isWhiteScreen = pct >= thresholdPct
        )
    }

    fun backupCookiesForClone(cloneId: String, url: String) {
        if (url.isBlank() || !url.startsWith("http")) return
        runCatching {
            val cookieStr = CookieManager.getInstance().getCookie(url)
            val file = File(getCloneDir(cloneId), "cookies.txt")
            if (!cookieStr.isNullOrBlank()) {
                file.writeText("$url\n$cookieStr")
            }
        }
    }

    fun restoreCookiesForClone(cloneId: String) {
        runCatching {
            val file = File(getCloneDir(cloneId), "cookies.txt")
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies(null)
            if (!file.exists()) return
            val lines = file.readLines()
            if (lines.size < 2) return
            val url = lines.first()
            val rawCookies = lines.drop(1).joinToString(";")
            rawCookies.split(";").forEach { cookie ->
                val trimmed = cookie.trim()
                if (trimmed.isNotEmpty()) {
                    cookieManager.setCookie(url, trimmed)
                }
            }
            cookieManager.flush()
        }
    }

    suspend fun deleteCloneVault(cloneId: String) = withContext(Dispatchers.IO) {
        runCatching { getCloneDir(cloneId).deleteRecursively() }
    }

    suspend fun clearAllThumbnails() = withContext(Dispatchers.IO) {
        runCatching {
            clonesRootDir.listFiles()?.forEach { dir ->
                File(dir, "thumbnail.jpg").delete()
            }
        }
    }

    suspend fun calculateVaultSizeKb(): Long = withContext(Dispatchers.IO) {
        val bytes = clonesRootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        (bytes / 1024L).coerceAtLeast(0L)
    }
}
