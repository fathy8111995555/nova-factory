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

    private val onBinder = Shizuku.OnBinderReceivedListener { probe() }
    private val onDead = Shizuku.OnBinderDeadListener { probe() }
    private val onResult = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == GRANT_CODE) {
            if (result == PackageManager.PERMISSION_GRANTED) {
                post(AccessEvent.GrantLanded)
                announce()
            } else {
                post(AccessEvent.GrantRefused)
            }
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
        val granted = running && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        post(AccessEvent.Probed(installed, running, granted))
    }

    fun askGrant() {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            probe()
            return
        }
        if (runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)) {
            post(AccessEvent.GrantLanded)
            return
        }
        runCatching { Shizuku.requestPermission(GRANT_CODE) }
            .onFailure { post(AccessEvent.Probed(true, true, false)) }
    }

    /**
     * Wireless pairing belongs to Shizuku, not to this app: on Android 11+ the code is typed in
     * Shizuku's own pairing screen. This opens it instead of pretending to pair from here.
     */
    fun openPairing() {
        val launch = context.packageManager.getLaunchIntentForPackage(MANAGER)
        if (launch == null) {
            post(AccessEvent.Probed(false, false, false))
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(launch) }.isSuccess
        if (opened) post(AccessEvent.PairingOpened) else post(AccessEvent.Probed(true, false, false))
    }

    fun reject() = post(AccessEvent.GrantRefused)

    fun cancel() = post(AccessEvent.AskCancelled)

    /** Setting up again forgets the decision this app kept, then reads the phone again. */
    fun reset() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(DECISION).apply()
        probe()
    }

    private fun managerInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(MANAGER, 0)
        true
    }.getOrDefault(false)

    /** The notification Fa asked for: it appears when Android actually grants the permission. */
    @SuppressLint("MissingPermission")
    private fun announce() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "صلاحيات نوفا", NotificationManager.IMPORTANCE_DEFAULT),
        )
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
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
        runCatching { manager.notify(NOTICE_ID, note) }
    }

    companion object {
        const val MANAGER = "moe.shizuku.privileged.api"
        private const val GRANT_CODE = 4213
        private const val CHANNEL = "nova_access"
        private const val NOTICE_ID = 4213
        private const val PREFS = "nova"
        private const val DECISION = "shizuku_decision"
    }
}
