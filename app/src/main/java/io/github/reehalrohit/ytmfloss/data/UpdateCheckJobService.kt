package io.github.reehalrohit.ytmfloss.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.reehalrohit.ytmfloss.MainActivity
import io.github.reehalrohit.ytmfloss.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Periodic background [JobService] (zero extra dependencies) that checks GitHub Releases
 * for a newer YTM Floss version every 12 hours and notifies the user once per release.
 */
class UpdateCheckJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var checkJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        if (!SettingsStore.getInstance(this).settings.value.autoCheckUpdates) {
            return false
        }
        checkJob?.cancel()
        checkJob = scope.launch {
            try {
                val result = AppUpdateChecker.checkForUpdate(applicationContext, manual = false)
                val info = result.getOrNull()
                if (info != null && AppUpdateChecker.shouldNotifyForVersion(applicationContext, info.version)) {
                    postUpdateNotification(applicationContext, info)
                    AppUpdateChecker.markNotified(applicationContext, info.version)
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        checkJob?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val JOB_ID = 4201
        const val CHANNEL_ID = "ytm_floss_updates"
        const val NOTIFICATION_ID = 4202
        const val EXTRA_OPEN_UPDATE_CHECK = "io.github.reehalrohit.ytmfloss.EXTRA_OPEN_UPDATE_CHECK"
        private const val CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L // 12 hours

        fun scheduleOrCancel(context: Context, enabled: Boolean) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            val component = ComponentName(context, UpdateCheckJobService::class.java)
            val alreadyScheduled = scheduler.allPendingJobs.any { it.id == JOB_ID }
            if (alreadyScheduled) return
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(CHECK_INTERVAL_MS)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(jobInfo) }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies when a new YTM Floss release is available on GitHub"
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun postUpdateNotification(context: Context, info: UpdateInfo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            ensureChannel(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATE_CHECK, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_widget_note)
                .setContentTitle("YTM Floss v${info.version} available")
                .setContentText("Tap to view changelog and download the update.")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }
}
