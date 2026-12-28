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
        val checks: Int,
        val observedState: String = "unknown",
        val observation: String = "Awaiting first check",
        val offlineReachableChecks: Int = 0,
        val unconfirmedChecks: Int = 0,
        val failures: Int = 0,
        val recoveries: Int = 0,
        val history: List<String> = emptyList()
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

    fun setEntityIds(ids: List<String>) {
        prefs.edit().putStringSet("entity_ids", ids.toSet()).apply()
    }

    fun entityIds(): Set<String> = prefs.getStringSet("entity_ids", emptySet())?.toSet().orEmpty()

    fun recordEntitySample(sample: String) {
        val timestamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        prefs.edit().putString("entity_sample", "$timestamp (HA state, may be cached)\n$sample").apply()
    }

    fun entitySample(): String = prefs.getString("entity_sample", "").orEmpty()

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
            currentNode != result.nodeId || !prefs.getBoolean("active", false)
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

        val observedAvailable = result.nodeAvailable.takeIf { result.serverConnected }
        val observation = WatchObservation.classify(
            result.serverConnected, observedAvailable, result.pingResults.values
        )
        val newState =
            when (
                observedAvailable
            ) {

                true ->
                    "online"

                false ->
                    "offline"

                null ->
                    oldState
            }

        if (
            observedAvailable == true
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
            observedAvailable == false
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

        val observedState = when (observedAvailable) {
            true -> "online"
            false -> "offline"
            null -> "unknown"
        }
        val previousObservation = prefs.getString("observation", "")
        val history = prefs.getString("history", "").orEmpty()
            .lineSequence().filter { it.isNotBlank() }.toList()
        val updatedHistory = if (previousObservation != observation.name) {
            (history + "$now|${observation.label}").takeLast(40)
        } else history
        val editor =
            prefs.edit()
                .putString("observed_state", observedState)
                .putString("observation", observation.name)
                .putString("history", updatedHistory.joinToString("\n"))
                .putInt("offline_reachable_checks", prefs.getInt("offline_reachable_checks", 0) +
                    if (observation == WatchObservation.OFFLINE_REACHABLE) 1 else 0)
                .putInt("unconfirmed_checks", prefs.getInt("unconfirmed_checks", 0) +
                    if (observedAvailable == null || result.pingResults.isEmpty()) 1 else 0)
                .putInt("failures", prefs.getInt("failures", 0) +
                    if (oldState == "online" && observedAvailable == false) 1 else 0)
                .putInt("recoveries", prefs.getInt("recoveries", 0) +
                    if (oldState == "offline" && observedAvailable == true) 1 else 0)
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
            observedAvailable == true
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
                ),
            observedState = prefs.getString("observed_state", "unknown").orEmpty(),
            observation = WatchObservation.values().firstOrNull {
                it.name == prefs.getString("observation", "")
            }?.label ?: "Awaiting first check",
            offlineReachableChecks = prefs.getInt("offline_reachable_checks", 0),
            unconfirmedChecks = prefs.getInt("unconfirmed_checks", 0),
            failures = prefs.getInt("failures", 0),
            recoveries = prefs.getInt("recoveries", 0),
            history = prefs.getString("history", "").orEmpty().lineSequence()
                .filter { it.isNotBlank() }.toList()
        )
    }
}