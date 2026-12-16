package com.nova.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.nova.ui.access.AccessEvent
import rikka.shizuku.Shizuku

/**
 * The one place that talks to Shizuku. It reports only what it can observe, and every method is
 * something a person pressed on the permissions page: pair, ask, refuse, cancel, set up again,
 * reconnect. Nothing here pretends a service is running because a library is present.
 */
class ShizukuAccess(private val context: Context, private val post: (AccessEvent) -> Unit) {

    /** What the last reading said, so a grant that arrives later is a change and not a first look. */
    private var probed = false
    private var granted = false
    private var announced = false

    private val onBinder = Shizuku.OnBinderReceivedListener { probe() }
    private val onDead = Shizuku.OnBinderDeadListener { probe() }
    private val onResult = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == GRANT_CODE) {
            if (result == PackageManager.PERMISSION_GRANTED) landed() else post(AccessEvent.GrantRefused)
        }
    }

    /** Listeners first, then the first honest reading. */
    fun start() {
        Shizuku.addBinderReceivedListenerSticky(onBinder)
        Shizuku.addBinderDeadListener(onDead)
        Shizuku.addRequestPermissionResultListener(onResult)
        probe()
    }

    fun close() {
        runCatching { Shizuku.removeBinderReceivedListener(onBinder) }
        runCatching { Shizuku.removeBinderDeadListener(onDead) }
        runCatching { Shizuku.removeRequestPermissionResultListener(onResult) }
    }

    fun probe() {
        val installed = managerInstalled()
        val running = installed && runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val isGranted = running && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        post(AccessEvent.Probed(installed, running, isGranted))
        /* The notification belongs to the grant, not to the button that asked for it: a grant that
           arrives from Shizuku's own app, or while the page is open, is the same event. The first
           reading only sets the baseline, so opening the app does not announce an old grant. */
        if (isGranted && probed && !granted) landed()
        probed = true
        granted = isGranted
    }

    fun askGrant() {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            probe()
            return
        }
        if (runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)) {
            landed()
            return
        }
        runCatching { Shizuku.requestPermission(GRANT_CODE) }
            .onFailure { post(AccessEvent.Probed(true, true, false)) }
    }

    /**
     * Wireless pairing is Shizuku's own screen inside Shizuku's own app: Android 11+ gives no public
     * way to open that screen from another app, and this app does not pair on its own. So this opens
     * the app, and the page says it opens the app - not that it opens the pairing screen.
     */
    fun openManager() {
        val launch = context.packageManager.getLaunchIntentForPackage(MANAGER)
        if (launch == null) {
            post(AccessEvent.Probed(false, false, false))
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(launch) }.isSuccess
        if (opened) post(AccessEvent.ManagerOpened) else post(AccessEvent.Probed(true, false, false))
    }

    fun reject() = post(AccessEvent.GrantRefused)

    fun cancel() = post(AccessEvent.AskCancelled)

    /**
     * Setting up again means one thing this app can actually do: forget the refusal it is showing and
     * read the phone again. The grant lives in Shizuku's own app, so the reading decides the state -
     * there is no local decision here to clear.
     */
    fun reset() = probe()

    private fun managerInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(MANAGER, 0)
        true
    }.getOrDefault(false)

    /** One grant, one notification, whichever path produced it. */
    private fun landed() {
        post(AccessEvent.GrantLanded)
        if (announced) return
        /* Only a notification that actually reached the phone counts as announced. Marking it before
           the permission check is how one refused notification permission lost the notice for good:
           the grant came back later, and the app had already decided it had told him. */
        if (announce()) announced = true
    }

    /** The notification Fa asked for. Returns whether it was actually posted. */
    @SuppressLint("MissingPermission")
    private fun announce(): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "صلاحيات نوفا", NotificationManager.IMPORTANCE_DEFAULT),
        )
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_access)
            .setContentTitle("نوفا اتوصلت بشيزوكو")
            .setContentText("الصلاحية اتفعّلت. افتح صفحة الصلاحيات لو عايز تراجعها.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return runCatching { manager.notify(NOTICE_ID, note) }.isSuccess
    }

    companion object {
        const val MANAGER = "moe.shizuku.privileged.api"
        private const val GRANT_CODE = 4213
        private const val CHANNEL = "nova_access"
        private const val NOTICE_ID = 4213
    }
}
