package com.example.speedmeter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock

class SpeedService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var nm: NotificationManager
    private lateinit var cm: ConnectivityManager
    private var lastBytes = 0L
    private var lastTime = 0L

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 1000)
        }
    }

    // Stops this service the moment mobile data goes away.
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            if (!NetReceiver.isMobileDataOn(this@SpeedService)) stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
        cm = getSystemService(ConnectivityManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Internet speed", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        startForeground(
            NOTIF_ID, buildNotification(0.0),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
        cm.registerNetworkCallback(
            NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build(),
            callback
        )
        lastBytes = TrafficStats.getTotalRxBytes()
        lastTime = SystemClock.elapsedRealtime()
        handler.postDelayed(ticker, 1000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        try { cm.unregisterNetworkCallback(callback) } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val bytes = TrafficStats.getTotalRxBytes()
        val dt = (now - lastTime) / 1000.0
        val speed = if (dt > 0 && bytes >= lastBytes) (bytes - lastBytes) / dt else 0.0
        lastBytes = bytes
        lastTime = now
        nm.notify(NOTIF_ID, buildNotification(speed))
    }

    private fun buildNotification(bytesPerSec: Double): Notification {
        val (value, unit) = format(bytesPerSec)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(Icon.createWithBitmap(iconBitmap(value, unit)))
            .setContentTitle("Download speed")
            .setContentText("$value $unit")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .build()
    }

    /** Returns e.g. ("850", "KB/s") or ("1.2", "MB/s"). */
    private fun format(bps: Double): Pair<String, String> {
        val kb = bps / 1024.0
        return when {
            kb >= 1024 * 10 -> Pair("%.0f".format(kb / 1024), "MB/s")
            kb >= 1000 -> Pair("%.1f".format(kb / 1024), "MB/s")
            else -> Pair("%.0f".format(kb), "KB/s")
        }
    }

    /** Draws the speed as a white 2-line icon for the status bar. */
    private fun iconBitmap(value: String, unit: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        p.textSize = if (value.length > 3) 52f else 64f
        c.drawText(value, size / 2f, 56f, p)
        p.textSize = 34f
        c.drawText(unit, size / 2f, 92f, p)
        return bmp
    }

    companion object {
        private const val CHANNEL = "speed"
        private const val NOTIF_ID = 1
    }
}
