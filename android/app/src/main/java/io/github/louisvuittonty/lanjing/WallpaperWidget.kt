package io.github.louisvuittonty.lanjing

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/** Small, privacy-conscious home-screen wallpaper preview. */
class WallpaperWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> showLoading(context, manager, id) }
        refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refresh(context)
    }

    private fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WallpaperWidget::class.java))
        if (ids.isEmpty()) return
        val pending = goAsync()
        val job = SupervisorJob()
        CoroutineScope(job + Dispatchers.IO).let { scope ->
            scope.launchSafely(pending, job) {
                try {
                    withTimeout(22_000L) {
                        val blocked = context.getSharedPreferences("local", Context.MODE_PRIVATE)
                            .getStringSet("blocked", emptySet()).orEmpty().toSet()
                        val page = wallPage(Options(sort = 0), 1, null, null)
                        val candidates = page.rows.filter { it.id !in blocked && safeThumb(it.thumb) }
                        if (candidates.isEmpty()) throw IllegalStateException("没有可用的安全壁纸")
                        val start = SecureRandom().nextInt(candidates.size)
                        var bmp: android.graphics.Bitmap? = null
                        var wall: Wall? = null
                        for (offset in candidates.indices) {
                            val candidate = candidates[(start + offset) % candidates.size]
                            bmp = download(candidate.thumb)
                            if (bmp != null) { wall = candidate; break }
                        }
                        val selectedBitmap = bmp ?: throw IllegalStateException("缩略图暂时无法加载")
                        if (wall == null) throw IllegalStateException("没有可用壁纸")
                        withContext(Dispatchers.Main) {
                            ids.forEach { id -> showImage(context, manager, id, selectedBitmap) }
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) { ids.forEach { showError(context, manager, it) } }
                }
            }
        }
    }

    private fun showLoading(c: Context, m: AppWidgetManager, id: Int) = update(c, m, id, "正在寻找壁纸…", null)
    private fun showError(c: Context, m: AppWidgetManager, id: Int) = update(c, m, id, "加载失败 · 点 ↻ 重试", null)
    private fun showImage(c: Context, m: AppWidgetManager, id: Int, bmp: android.graphics.Bitmap) = update(c, m, id, "岚镜 · 随机壁纸", bmp)

    private fun update(c: Context, m: AppWidgetManager, id: Int, title: String, bmp: android.graphics.Bitmap?) {
        val rv = RemoteViews(c.packageName, R.layout.wallpaper_widget)
        rv.setTextViewText(R.id.widget_title, title)
        if (bmp != null) rv.setImageViewBitmap(R.id.widget_image, bmp)
        else rv.setImageViewBitmap(R.id.widget_image, null)
        val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        rv.setOnClickPendingIntent(R.id.widget_image, open)
        val retry = PendingIntent.getBroadcast(c, id + 41000, Intent(c, WallpaperWidget::class.java).setAction(ACTION_REFRESH), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        rv.setOnClickPendingIntent(R.id.widget_refresh, retry)
        m.updateAppWidget(id, rv)
    }

    companion object {
        private const val ACTION_REFRESH = "io.github.louisvuittonty.lanjing.WIDGET_REFRESH"
        private fun safeThumb(raw: String): Boolean = try {
            val u = Uri.parse(raw)
            u.scheme == "https" && u.host == "th.wallhaven.cc" && u.userInfo == null && u.port == -1
        } catch (_: Exception) { false }

        /** Strict host/TLS validation; no redirects, bounded response and decode size. */
        private suspend fun download(raw: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
            if (!safeThumb(raw)) return@withContext null
            val conn = (URL(raw).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 5_000
                readTimeout = 7_000
                requestMethod = "GET"
                setRequestProperty("Accept", "image/*")
                setRequestProperty("User-Agent", "Lanjing-Widget/1.0")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                val len = conn.contentLengthLong
                if (len > 3_000_000L) return@withContext null
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (out.size() + n > 3_000_000) return@withContext null
                        out.write(buf, 0, n)
                    }
                }
                val bytes = out.toByteArray()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                var sample = 1
                while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 900) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            } catch (_: Exception) { null } finally { conn.disconnect() }
        }
    }
}

private fun CoroutineScope.launchSafely(pending: android.content.BroadcastReceiver.PendingResult, job: kotlinx.coroutines.Job, block: suspend () -> Unit) {
    launch {
        try { block() } finally { pending.finish(); job.cancel() }
    }
}
