package org.halolibre.app.ride

import org.halolibre.core.tr
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import org.halolibre.app.MainActivity
import org.halolibre.app.R
import org.halolibre.app.graph
import org.halolibre.core.Fix

/** Garde le GPS et le Bluetooth actifs, écran éteint, pendant une sortie. */
class RideService : Service(), LocationListener {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val location = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (location != PackageManager.PERMISSION_GRANTED || !graph.ride.state.value.active) {
            stopSelf()
            return START_NOT_STICKY
        }
        val types = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, 1, notification(), types)
        if (wakeLock == null) {
            wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "halolibre:sortie").apply { acquire(12 * 3600_000L) }
            val manager = getSystemService(LOCATION_SERVICE) as LocationManager
            manager.removeUpdates(this)
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Sortie en cours", "Ride in progress"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_ring)
            .setContentTitle(tr("Sortie en cours", "Ride in progress"))
            .setContentText(tr("HaloLibre enregistre le trajet et pilote le SmartHalo.", "HaloLibre is recording the ride and driving the SmartHalo."))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onLocationChanged(l: Location) {
        graph.ride.onFix(
            Fix(
                time = l.time, lat = l.latitude, lon = l.longitude,
                ele = if (l.hasAltitude()) l.altitude else null,
                accuracy = if (l.hasAccuracy()) l.accuracy.toDouble() else 50.0,
                speed = if (l.hasSpeed()) l.speed.toDouble() else null,
            ),
            if (l.hasBearing()) l.bearing.toDouble() else null,
        )
    }

    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit
    @Deprecated("Android 9 et antérieurs")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onDestroy() {
        (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "sortie"
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RideService::class.java))
        }
        fun stop(context: Context) { context.stopService(Intent(context, RideService::class.java)) }
    }
}
