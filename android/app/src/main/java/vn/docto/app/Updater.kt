package vn.docto.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Tự cập nhật: đọc apk/version.json trên repo, có bản mới thì báo; anh bấm thì tải về,
 * kiểm SHA-256 khớp rồi mới mở trình cài đặt. Android còn tự chặn nếu khác khoá ký.
 */
object Updater {
    private const val BASE = "https://raw.githubusercontent.com/nguyenduclong93/Readout/main/apk/"
    private const val CH = "update"

    data class Info(val code: Int, val name: String, val sha: String, val notes: String)

    fun fetch(): Info? = try {
        val con = URL(BASE + "version.json?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        con.connectTimeout = 10000; con.readTimeout = 15000
        val j = JSONObject(con.inputStream.bufferedReader().readText()); con.disconnect()
        Info(j.getInt("versionCode"), j.optString("versionName"), j.getString("sha256").lowercase(), j.optString("notes"))
    } catch (e: Exception) { null }

    fun current(c: Context): Int = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode.toInt()

    /** Tải APK về bộ nhớ đệm, trả về file nếu SHA-256 khớp. Chạy ngoài luồng giao diện. */
    fun download(c: Context, info: Info): File? {
        val dir = File(c.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "doc-${info.code}.apk")
        return try {
            val con = URL(BASE + "doc.apk?t=" + info.code).openConnection() as HttpURLConnection
            con.connectTimeout = 15000; con.readTimeout = 60000
            val md = MessageDigest.getInstance("SHA-256")
            con.inputStream.use { inp -> f.outputStream().use { out ->
                val buf = ByteArray(16384)
                while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n); out.write(buf, 0, n) }
            } }
            con.disconnect()
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (got == info.sha) f else { f.delete(); null }
        } catch (e: Exception) { f.delete(); null }
    }

    fun install(c: Context, f: File) {
        val uri = FileProvider.getUriForFile(c, "vn.docto.app.files", f)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Kiểm tối đa mỗi ngày một lần (gọi khi dịch vụ chạy); có bản mới thì hiện thông báo. */
    fun checkDaily(c: Context) {
        val p = c.getSharedPreferences("doc", 0)
        val now = System.currentTimeMillis()
        if (now - p.getLong("updChecked", 0) < 20 * 3600_000L) return
        p.edit().putLong("updChecked", now).apply()
        Thread {
            val i = fetch() ?: return@Thread
            if (i.code > current(c)) notifyNew(c, i)
        }.start()
    }

    private fun notifyNew(c: Context, info: Info) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Cập nhật", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).putExtra("update", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Đọc có bản mới ${info.name}").setContentText(info.notes.ifBlank { "Bấm để cập nhật" })
            .setContentIntent(pi).setAutoCancel(true).build()
        try { nm.notify(7, n) } catch (e: SecurityException) { }
    }
}
