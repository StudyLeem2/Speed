package com.example.speedmeter

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest

/**
 * Woken by the system whenever a cellular network appears or disappears
 * (no always-running service needed). Starts or stops SpeedService accordingly.
 */
class NetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                register(context)
                sync(context)
            }
            ACTION_NET_CHANGE -> sync(context)
        }
    }

    companion object {
        const val ACTION_NET_CHANGE = "com.example.speedmeter.NET_CHANGE"

        /** Ask the system to wake us on every cellular network change. */
        fun register(context: Context) {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val pi = PendingIntent.getBroadcast(
                context, 0,
                Intent(context, NetReceiver::class.java).setAction(ACTION_NET_CHANGE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            cm.registerNetworkCallback(request, pi)
        }

        @Suppress("DEPRECATION")
        fun isMobileDataOn(context: Context): Boolean {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            return cm.allNetworks.any {
                val caps = cm.getNetworkCapabilities(it)
                caps != null &&
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }

        /** Start the service if mobile data is on, stop it if not. */
        fun sync(context: Context) {
            val svc = Intent(context, SpeedService::class.java)
            if (isMobileDataOn(context)) {
                try {
                    context.startForegroundService(svc)
                } catch (e: Exception) {
                    // Android may block background starts on some devices/versions.
                }
            } else {
                context.stopService(svc)
            }
        }
    }
}
