package vn.docto.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat

/**
 * Báo ngay khi nút đọc bị tắt (anh tắt nhầm, máy tự tắt sau cập nhật hoặc khi tiết kiệm pin),
 * giống Wispr Flow: một thông báo cố định "Đọc đang tắt", chạm là mở thẳng chỗ bật lại.
 */
object Guard {
    private const val CH = "guard"
    private const val ID = 9

    fun serviceOn(c: Context): Boolean {
        val want = ComponentName(c, ReaderService::class.java).flattenToString()
        val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return list.split(':').any { it.equals(want, true) }
    }

    /** Kiểm và hiện/ẩn thông báo theo trạng thái thật. */
    fun check(c: Context) { if (serviceOn(c)) clear(c) else warn(c) }

    fun warn(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Nút đọc bị tắt", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).putExtra("enable", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Đọc đang tắt")
            .setContentText("Chạm để bật lại nút đọc to")
            .setContentIntent(pi).setOngoing(true).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()
        try { nm.notify(ID, n) } catch (e: SecurityException) { }
    }

    fun clear(c: Context) { c.getSystemService(NotificationManager::class.java).cancel(ID) }

    /** Khởi động lại máy hoặc vừa cập nhật app: kiểm xem nút đọc còn bật không. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { check(c) }
    }
}
