package vn.docto.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * Thông báo ghim khi nút đọc đang bật. Điều khiển thẳng từ thanh thông báo:
 * chạm thông báo = mở menu nổi (tốc độ, đọc tiếp, dừng); nút Đọc trang / Đọc tiếp (hoặc Dừng); Ẩn-Hiện nút nổi.
 */
object Pin {
    private const val CH = "pin"
    private const val ID = 11
    const val TOGGLE = "vn.docto.app.TOGGLE_BUBBLE"
    const val MENU = "vn.docto.app.MENU"
    const val READ = "vn.docto.app.READ"
    const val RESUME = "vn.docto.app.RESUME"
    const val STOP = "vn.docto.app.STOP"

    fun shown(c: Context) = c.getSharedPreferences("doc", 0).getBoolean("bubble_on", true)

    fun setShown(c: Context, on: Boolean) {
        c.getSharedPreferences("doc", 0).edit().putBoolean("bubble_on", on).apply()
    }

    private fun pi(c: Context, action: String, code: Int) = PendingIntent.getBroadcast(c, code,
        Intent(c, Receiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun post(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Nút đọc (ghim)", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
        })
        val on = shown(c)
        val busy = Speaker.speaking || ReaderService.instance?.storyOn == true
        val pos = StoryPos.load(c)
        val text = when {
            ReaderService.instance?.storyOn == true -> "Đang nghe truyện. Chạm để chỉnh tốc độ"
            Speaker.speaking -> "Đang đọc. Chạm để chỉnh tốc độ"
            pos != null -> "Đọc dở: ${pos.title}"
            else -> "Chạm để mở menu đọc"
        }
        val b = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (on) "Đọc" else "Đọc · nút nổi đang ẩn")
            .setContentText(text)
            .setContentIntent(pi(c, MENU, 4))
            .setOngoing(true).setSilent(true).setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (busy) b.addAction(0, "Dừng", pi(c, STOP, 7))
        else {
            b.addAction(0, "Đọc trang", pi(c, READ, 6))
            if (pos != null) b.addAction(0, "Đọc tiếp", pi(c, RESUME, 8))
        }
        b.addAction(0, if (on) "Ẩn nút" else "Hiện nút", pi(c, TOGGLE, 5))
        try { nm.notify(ID, b.build()) } catch (e: SecurityException) { }
    }

    fun clear(c: Context) { c.getSystemService(NotificationManager::class.java).cancel(ID) }

    class Receiver : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val svc = ReaderService.instance
            when (i.action) {
                TOGGLE -> { setShown(c, !shown(c)); svc?.applyBubble() ?: post(c) }
                MENU, READ, RESUME, STOP -> svc?.command(i.action!!)
            }
        }
    }
}
