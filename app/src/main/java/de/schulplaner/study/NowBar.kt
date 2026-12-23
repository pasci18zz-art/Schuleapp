package de.schulplaner.study

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Hilfen rund um Live-Mitteilungen (Android 16 "Live Updates", bei Samsung Now Bar).
 * Die neuen Schnittstellen werden per Reflection angesprochen, damit die App auch mit älterem SDK baut.
 */
object NowBar {
    enum class State { UNSUPPORTED, BLOCKED, ALLOWED }

    /** Darf die App überhaupt Live-Mitteilungen zeigen (Einstellung des Nutzers)? */
    fun state(ctx: Context): State {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return State.UNSUPPORTED
        val m = runCatching { NotificationManager::class.java.getMethod("canPostPromotedNotifications") }.getOrNull()
            ?: return State.UNSUPPORTED
        val ok = runCatching { m.invoke(nm) as Boolean }.getOrDefault(false)
        return if (ok) State.ALLOWED else State.BLOCKED
    }

    /** Wird die laufende Lern-Mitteilung gerade wirklich als Live-Mitteilung gezeigt? null = keine aktiv. */
    fun studyPromoted(ctx: Context, id: Int): Boolean? {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return null
        val sbn = runCatching { nm.activeNotifications.firstOrNull { it.id == id } }.getOrNull() ?: return null
        val flag = runCatching { Notification::class.java.getField("FLAG_PROMOTED_ONGOING").getInt(null) }.getOrNull() ?: return null
        return sbn.notification.flags and flag != 0
    }

    /** Ist der Lernzeit-Kanal so leise gestellt, dass er nicht befördert werden kann? */
    fun channelTooLow(ctx: Context, channel: String): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        val ch = nm.getNotificationChannel(channel) ?: return false
        return ch.importance <= NotificationManager.IMPORTANCE_MIN
    }

    /** Öffnet die Einstellung für Live-Mitteilungen dieser App (sonst die normalen Mitteilungs-Einstellungen). */
    fun openSettings(ctx: Context) {
        val pkg = ctx.packageName
        val tries = listOf(
            Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS").putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
        )
        for (i in tries) {
            val ok = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (ok) return
        }
    }
}
