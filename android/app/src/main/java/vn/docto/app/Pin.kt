package vn.docto.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * Thông báo ghim khi nút đọc đang bật: một nút "Hiện nút đọc" / "Ẩn nút đọc".
 * Bình thường để ẩn cho gọn màn hình, lên xe thì kéo thông báo xuống bật lên.
 */
object Pin {
    private const val CH = "pin"
    private const val ID = 11
    const val ACTION = "vn.docto.app.TOGGLE_BUBBLE"

    fun shown(c: Context) = c.getSharedPreferences("doc", 0).getBoolean("bubble_on", true)

    fun setShown(c: Context, on: Boolean) {
        c.getSharedPreferences("doc", 0).edit().putBoolean("bubble_on", on).apply()
    }

    fun post(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Nút đọc (ghim)", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
        })
        val on = shown(c)
        val toggle = PendingIntent.getBroadcast(c, 5, Intent(c, Receiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(c, 6, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (on) "Nút đọc đang hiện" else "Nút đọc đang ẩn")
            .setContentText(if (on) "Chạm \"Ẩn nút đọc\" khi không cần" else "Lên xe? Chạm \"Hiện nút đọc\"")
            .setContentIntent(toggle)
            .addAction(0, if (on) "Ẩn nút đọc" else "Hiện nút đọc", toggle)
            .addAction(0, "Mở app", open)
            .setOngoing(true).setSilent(true).setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW).build()
        try { nm.notify(ID, n) } catch (e: SecurityException) { }
    }

    fun clear(c: Context) { c.getSystemService(NotificationManager::class.java).cancel(ID) }

    class Receiver : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val on = !shown(c)
            setShown(c, on)
            ReaderService.instance?.applyBubble() ?: post(c)
        }
    }
}
