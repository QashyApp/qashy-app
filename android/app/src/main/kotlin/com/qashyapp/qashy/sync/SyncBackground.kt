package com.qashyapp.qashy.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.IBinder
import android.util.Log
import com.qashyapp.qashy.QashyApp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.opening
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The check now and then while Qashy is closed: a short while of listening and calling. */
class SyncJob : JobService() {
    private val scope = MainScope()

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as QashyApp).container
        scope.launch {
            try {
                if (container.openForSync()) withTimeoutOrNull(WINDOW) { container.sync.keepRunning() }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                android.util.Log.w("Qashy", "A sync check did not finish", error)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return false
    }

    companion object {
        private const val ID = 1
        private val WINDOW = 30.seconds

        fun schedule(context: Context, on: Boolean) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!on) {
                jobs.cancel(ID)
            } else if (jobs.getPendingJob(ID) == null) {
                val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
                jobs.schedule(
                    JobInfo.Builder(ID, ComponentName(context, SyncJob::class.java))
                        .setPeriodic(30.minutes.inWholeMilliseconds)
                        .setRequiredNetwork(wifi)
                        .setRequiresBatteryNotLow(true)
                        .setPersisted(true)
                        .build(),
                )
            }
        }
    }
}

/** Instant sync: stays running, under a notification that says so. */
class SyncService : Service() {
    private val scope = MainScope()
    private var started = false
    private val container by lazy { (application as QashyApp).container }

    /** A password that keeps the records shut keeps them from syncing. */
    private val locked get() = container.locker.passwordOn.value && container.locker.opened.value == null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (error: Exception) {
            Log.w("Qashy", "Could not keep instant sync in the foreground", error)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            scope.launch {
                try {
                    // Android may have restarted it after the switch was turned off.
                    if (!container.settings.settings.first().instantSync) {
                        stopSelf()
                    } else {
                        // A password keeps the records shut; the notification already says so.
                        // Anything else that cannot open them has nothing to stay ready for.
                        val opened = container.openForSync()
                        if (!opened && !container.locker.passwordOn.value) {
                            stopSelf()
                            return@launch
                        }
                        launch {
                            combine(container.locker.opened, container.locker.passwordOn) { _, _ -> locked }.distinctUntilChanged()
                                .collect { getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification()) }
                        }
                        container.sync.keepRunning()
                    }
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    Log.w("Qashy", "Instant sync stopped", error)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.sync), NotificationManager.IMPORTANCE_MIN),
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_sync)
            .setContentTitle(getString(if (locked) R.string.sync_unlock else R.string.sync_ready))
            .setContentText(if (locked) null else getString(R.string.sync_ready_note))
            .setContentIntent(opening(null))
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val NOTIFICATION = 2
        private const val CHANNEL = "sync"

        /** Only from the screen or after a restart: Android refuses it at other times. */
        fun set(context: Context, on: Boolean) {
            val service = Intent(context, SyncService::class.java)
            if (!on) {
                context.stopService(service)
                return
            }
            try {
                context.startForegroundService(service)
            } catch (error: Exception) {
                Log.w("Qashy", "Could not start instant sync", error)
            }
        }
    }
}

/** Brings instant sync back after a restart or an update. */
class SyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val container = (context.applicationContext as QashyApp).container
        val pending = goAsync()
        container.inBackground {
            try {
                if (container.settings.settings.first().instantSync) SyncService.set(context, true)
            } finally {
                pending.finish()
            }
        }
    }
}
