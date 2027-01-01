package app.liuku

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*

/** Does nothing but tell Android to leave the connection alone while another app is in front. */
class LinkService : Service() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.createConfigurationContext(base.chosenLanguage()))
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("link", getString(R.string.connection), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "link").setSmallIcon(R.drawable.ic_link).setContentTitle(getString(R.string.connected_note)).setContentIntent(open).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n)
        return START_NOT_STICKY
    }

    companion object {
        /** Android may refuse this when the app is in the background; the connection then goes on without it. */
        fun set(c: Context, on: Boolean) {
            val i = Intent(c, LinkService::class.java)
            try { if (on) c.startForegroundService(i) else c.stopService(i) } catch (e: IllegalStateException) { android.util.Log.w("Liuku", "service", e) }
        }
    }
}
