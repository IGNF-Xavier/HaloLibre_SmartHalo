package org.halolibre.app.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.halolibre.app.graph

/**
 * Fait clignoter l'anneau pour un appel ou un message pendant une sortie.
 * Seule la catégorie de la notification est lue, jamais son contenu ni son expéditeur.
 */
class PhoneAlerts : NotificationListenerService() {
    private var lastKey: String? = null
    private var lastAt = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!graph.settings.value.phoneAlerts || sbn.packageName == packageName) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val call = n.category == Notification.CATEGORY_CALL
        if (!call && n.category != Notification.CATEGORY_MESSAGE) return
        val now = System.currentTimeMillis()
        if (now - lastAt < if (sbn.key == lastKey) 15_000 else 4_000) return
        lastKey = sbn.key
        lastAt = now
        graph.ride.phoneAlert(call)
    }
}
