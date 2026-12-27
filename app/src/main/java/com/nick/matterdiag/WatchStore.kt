package com.nick.matterdiag

import android.content.Context

class WatchStore(
    context: Context
) {

    data class Snapshot(
        val active: Boolean,
        val nodeId: Long,
        val deviceName: String,
        val intervalMs: Long,
        val startedAt: Long,
        val lastCheck: Long,
        val nodeState: String,
        val pingState: String,
        val lastOnline: Long,
        val lastSuccessfulPing: Long,
        val offlineSince: Long,
        val onlineSince: Long,
        val lastRecovery: Long,
        val lastFailureAfterMs: Long,
        val lastInterview: String,
        val addresses: String,
        val conclusion: String,
        val error: String,
        val checks: Int
    )

    private val prefs =
        context.getSharedPreferences(
            "matter_watch",
            Context.MODE_PRIVATE
        )

    fun start(
        nodeId: Long,
        deviceName: String,
        intervalMs: Long
    ) {

        prefs.edit()
            .clear()
            .putBoolean("active", true)
            .putLong("node_id", nodeId)
            .putString("device_name", deviceName)
            .putLong("interval_ms", intervalMs)
            .putLong("started_at", System.currentTimeMillis())
            .putString("node_state", "unknown")
            .putString("ping_state", "unknown")
            .apply()
    }

    fun stop() {

        prefs.edit()
            .putBoolean(
                "active",
                false
            )
            .apply()
    }

    @Synchronized
    fun record(
        result: MatterServerClient.DiagnosticResult
    ) {

        val currentNode =
            prefs.getLong(
                "node_id",
                -1L
            )

        if (
            currentNode != result.nodeId
        ) {
            return
        }

        val now =
            System.currentTimeMillis()

        val oldState =
            prefs.getString(
                "node_state",
                "unknown"
            ) ?: "unknown"

        var onlineSince =
            prefs.getLong(
                "online_since",
                0L
            )

        var offlineSince =
            prefs.getLong(
                "offline_since",
                0L
            )

        var lastRecovery =
            prefs.getLong(
                "last_recovery",
                0L
            )

        var lastFailureAfterMs =
            prefs.getLong(
                "last_failure_after_ms",
                0L
            )

        val newState =
            when (
                result.nodeAvailable
            ) {

                true ->
                    "online"

                false ->
                    "offline"

                null ->
                    oldState
            }

        if (
            result.nodeAvailable == true
        ) {

            if (
                oldState != "online"
            ) {

                onlineSince =
                    now

                if (
                    oldState == "offline"
                ) {

                    lastRecovery =
                        now
                }
            }

            offlineSince =
                0L
        }

        if (
            result.nodeAvailable == false
        ) {

            if (
                oldState != "offline"
            ) {

                offlineSince =
                    now

                if (
                    onlineSince > 0L
                ) {

                    lastFailureAfterMs =
                        now - onlineSince
                }
            }
        }

        val anyPing =
            result.pingResults
                .values
                .any {
                    it
                }

        val pingState =
            when {

                result.pingResults.isEmpty() ->
                    "unknown"

                anyPing ->
                    "success"

                else ->
                    "failed"
            }

        val editor =
            prefs.edit()
                .putLong(
                    "last_check",
                    now
                )
                .putString(
                    "node_state",
                    newState
                )
                .putString(
                    "ping_state",
                    pingState
                )
                .putLong(
                    "online_since",
                    onlineSince
                )
                .putLong(
                    "offline_since",
                    offlineSince
                )
                .putLong(
                    "last_recovery",
                    lastRecovery
                )
                .putLong(
                    "last_failure_after_ms",
                    lastFailureAfterMs
                )
                .putString(
                    "last_interview",
                    result.lastInterview
                        ?: ""
                )
                .putString(
                    "addresses",
                    result.addresses
                        .joinToString("\n")
                )
                .putString(
                    "conclusion",
                    result.conclusion
                )
                .putString(
                    "error",
                    result.error
                        ?: ""
                )
                .putInt(
                    "checks",
                    prefs.getInt(
                        "checks",
                        0
                    ) + 1
                )

        if (
            result.nodeAvailable == true
        ) {

            editor.putLong(
                "last_online",
                now
            )
        }

        if (
            anyPing
        ) {

            editor.putLong(
                "last_successful_ping",
                now
            )
        }

        editor.apply()
    }

    fun snapshot():
        Snapshot {

        return Snapshot(
            active =
                prefs.getBoolean(
                    "active",
                    false
                ),

            nodeId =
                prefs.getLong(
                    "node_id",
                    -1L
                ),

            deviceName =
                prefs.getString(
                    "device_name",
                    ""
                ).orEmpty(),

            intervalMs =
                prefs.getLong(
                    "interval_ms",
                    300000L
                ),

            startedAt =
                prefs.getLong(
                    "started_at",
                    0L
                ),

            lastCheck =
                prefs.getLong(
                    "last_check",
                    0L
                ),

            nodeState =
                prefs.getString(
                    "node_state",
                    "unknown"
                ) ?: "unknown",

            pingState =
                prefs.getString(
                    "ping_state",
                    "unknown"
                ) ?: "unknown",

            lastOnline =
                prefs.getLong(
                    "last_online",
                    0L
                ),

            lastSuccessfulPing =
                prefs.getLong(
                    "last_successful_ping",
                    0L
                ),

            offlineSince =
                prefs.getLong(
                    "offline_since",
                    0L
                ),

            onlineSince =
                prefs.getLong(
                    "online_since",
                    0L
                ),

            lastRecovery =
                prefs.getLong(
                    "last_recovery",
                    0L
                ),

            lastFailureAfterMs =
                prefs.getLong(
                    "last_failure_after_ms",
                    0L
                ),

            lastInterview =
                prefs.getString(
                    "last_interview",
                    ""
                ).orEmpty(),

            addresses =
                prefs.getString(
                    "addresses",
                    ""
                ).orEmpty(),

            conclusion =
                prefs.getString(
                    "conclusion",
                    ""
                ).orEmpty(),

            error =
                prefs.getString(
                    "error",
                    ""
                ).orEmpty(),

            checks =
                prefs.getInt(
                    "checks",
                    0
                )
        )
    }
}