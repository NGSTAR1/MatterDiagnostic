package com.nick.matterdiag

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class MatterWatchService :
    Service() {

    companion object {

        const val ACTION_START =
            "com.nick.matterdiag.START_WATCH"

        const val ACTION_STOP =
            "com.nick.matterdiag.STOP_WATCH"

        const val EXTRA_NODE_ID =
            "node_id"

        const val EXTRA_DEVICE_NAME =
            "device_name"

        const val EXTRA_INTERVAL_MS =
            "interval_ms"

        private const val CHANNEL_ID =
            "matter_watch"

        private const val NOTIFICATION_ID =
            3001

        private const val MATTER_SERVER_URL =
            "ws://192.168.0.225:5580/ws"
    }

    @Volatile
    private var running =
        false

    private var worker:
        Thread? =
        null

    private val watchStore by lazy {

        WatchStore(
            applicationContext
        )
    }

    override fun onBind(
        intent: Intent?
    ): IBinder? {

        return null
    }

    override fun onCreate() {

        super.onCreate()

        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (
            intent?.action ==
            ACTION_STOP
        ) {

            stopWatching()

            return START_NOT_STICKY
        }

        val snapshot =
            watchStore.snapshot()

        val nodeId =
            intent?.getLongExtra(
                EXTRA_NODE_ID,
                -1L
            )
                ?.takeIf {
                    it > 0L
                }
                ?: snapshot.nodeId

        val deviceName =
            intent?.getStringExtra(
                EXTRA_DEVICE_NAME
            )
                ?.takeIf {
                    it.isNotBlank()
                }
                ?: snapshot.deviceName

        val intervalMs =
            intent?.getLongExtra(
                EXTRA_INTERVAL_MS,
                300000L
            )
                ?: snapshot.intervalMs

        if (
            nodeId <= 0L
        ) {

            stopSelf()

            return START_NOT_STICKY
        }

        if (
            intent?.action ==
            ACTION_START
        ) {

            watchStore.start(
                nodeId =
                    nodeId,

                deviceName =
                    deviceName,

                intervalMs =
                    intervalMs
            )
        }

        startForegroundNow(
            title =
                "Watching Matter Node $nodeId",

            text =
                "$deviceName • Starting diagnostic"
        )

        startWorker(
            nodeId =
                nodeId,

            deviceName =
                deviceName,

            intervalMs =
                intervalMs
                    .coerceAtLeast(
                        60000L
                    )
        )

        return START_STICKY
    }

    private fun startWorker(
        nodeId: Long,
        deviceName: String,
        intervalMs: Long
    ) {

        running =
            false

        worker?.interrupt()

        running =
            true

        worker =
            Thread {

                val client =
                    MatterServerClient(
                        MATTER_SERVER_URL
                    )

                while (
                    running
                ) {

                    try {

                        val result =
                            client.diagnoseNode(
                                nodeId =
                                    nodeId,

                                attempts =
                                    2
                            )

                        watchStore.record(
                            result
                        )

                        writeLog(
                            deviceName,
                            result
                        )

                        updateNotification(
                            nodeId,
                            deviceName,
                            result
                        )

                    } catch (
                        t: Throwable
                    ) {

                        AppLog.add(
                            applicationContext,
                            "WATCH Node $nodeId ERROR: " +
                                "${t.javaClass.simpleName}: " +
                                "${t.message ?: "No message"}"
                        )

                        updateNotificationText(
                            "Watching Matter Node $nodeId",
                            "Diagnostic error — will retry"
                        )
                    }

                    try {

                        Thread.sleep(
                            intervalMs
                        )

                    } catch (
                        interrupted:
                            InterruptedException
                    ) {

                        break
                    }
                }

            }.apply {

                name =
                    "MatterNodeWatch"

                start()
            }
    }

    private fun writeLog(
        deviceName: String,
        result:
            MatterServerClient.DiagnosticResult
    ) {

        val node =
            result.nodeId

        val ping =
            when {

                result.pingResults
                    .values
                    .any {
                        it
                    } ->

                    "PING OK"

                result.pingResults
                    .isNotEmpty() ->

                    "PING FAILED"

                else ->

                    "PING UNKNOWN"
            }

        val state =
            when (
                result.nodeAvailable
            ) {

                true ->
                    "ONLINE"

                false ->
                    "OFFLINE"

                null ->
                    "UNKNOWN"
            }

        AppLog.add(
            applicationContext,
            "WATCH $deviceName • Node $node • " +
                "$state • $ping"
        )

        for (
            entry in
            result.pingResults
        ) {

            AppLog.add(
                applicationContext,
                "WATCH Node $node ping " +
                    "${entry.key} = ${entry.value}"
            )
        }

        if (
            !result.error.isNullOrBlank()
        ) {

            AppLog.add(
                applicationContext,
                "WATCH Node $node error: ${result.error}"
            )
        }
    }

    private fun updateNotification(
        nodeId: Long,
        deviceName: String,
        result:
            MatterServerClient.DiagnosticResult
    ) {

        val anyPing =
            result.pingResults
                .values
                .any {
                    it
                }

        val text =
            when {

                !result.success &&
                !result.serverConnected ->

                    "Matter Server unreachable — retrying"

                result.nodeAvailable ==
                    true &&
                    anyPing ->

                    "$deviceName • ONLINE • ping OK"

                result.nodeAvailable ==
                    true ->

                    "$deviceName • ONLINE"

                result.nodeAvailable ==
                    false &&
                    anyPing ->

                    "$deviceName • OFFLINE • network reachable"

                result.nodeAvailable ==
                    false ->

                    "$deviceName • OFFLINE • ping failed"

                else ->

                    "$deviceName • status unknown"
            }

        updateNotificationText(
            "Watching Matter Node $nodeId",
            text
        )
    }

    private fun startForegroundNow(
        title: String,
        text: String
    ) {

        val notification =
            buildNotification(
                title,
                text
            )

        val type =
            if (
                Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ) {

                ServiceInfo
                    .FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE

            } else {

                0
            }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            type
        )
    }

    private fun updateNotificationText(
        title: String,
        text: String
    ) {

        val manager =
            getSystemService(
                NOTIFICATION_SERVICE
            ) as NotificationManager

        manager.notify(
            NOTIFICATION_ID,
            buildNotification(
                title,
                text
            )
        )
    }

    private fun buildNotification(
        title: String,
        text: String
    ): android.app.Notification {

        val openIntent =
            Intent(
                this,
                MainActivity::class.java
            )

        val openPendingIntent =
            PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )

        val stopIntent =
            Intent(
                this,
                MatterWatchService::class.java
            ).apply {

                action =
                    ACTION_STOP
            }

        val stopPendingIntent =
            PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )

        return NotificationCompat
            .Builder(
                this,
                CHANNEL_ID
            )
            .setSmallIcon(
                android.R.drawable
                    .stat_notify_sync
            )
            .setContentTitle(
                title
            )
            .setContentText(
                text
            )
            .setContentIntent(
                openPendingIntent
            )
            .setOngoing(
                true
            )
            .setOnlyAlertOnce(
                true
            )
            .setCategory(
                NotificationCompat
                    .CATEGORY_SERVICE
            )
            .addAction(
                android.R.drawable
                    .ic_menu_close_clear_cancel,
                "Stop watch",
                stopPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.O
        ) {

            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    "Matter Node Watch",
                    NotificationManager
                        .IMPORTANCE_LOW
                ).apply {

                    description =
                        "Background Matter node diagnostics"
                }

            val manager =
                getSystemService(
                    NOTIFICATION_SERVICE
                ) as NotificationManager

            manager.createNotificationChannel(
                channel
            )
        }
    }

    private fun stopWatching() {

        running =
            false

        worker?.interrupt()

        worker =
            null

        watchStore.stop()

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.N
        ) {

            stopForeground(
                STOP_FOREGROUND_REMOVE
            )

        } else {

            @Suppress("DEPRECATION")
            stopForeground(
                true
            )
        }

        stopSelf()
    }

    override fun onDestroy() {

        running =
            false

        worker?.interrupt()

        super.onDestroy()
    }
}