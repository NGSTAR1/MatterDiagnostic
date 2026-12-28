package com.nick.matterdiag

/**
 * Classifies observations without turning a missing response into a network failure.
 * The controller's availability flag is an observation, not proof of CASE success.
 */
enum class WatchObservation(val label: String) {
    ONLINE_REACHABLE("Matter online / ping responded"),
    ONLINE_PING_FAILED("Matter online / known addresses did not respond"),
    ONLINE_PING_UNKNOWN("Matter online / ping unconfirmed"),
    OFFLINE_REACHABLE("Matter offline / network reachable"),
    OFFLINE_PING_FAILED("Matter offline / known addresses did not respond"),
    OFFLINE_PING_UNKNOWN("Matter offline / ping unconfirmed"),
    SERVER_UNREACHABLE("Matter Server connection unconfirmed"),
    AVAILABILITY_UNKNOWN("Matter availability unconfirmed");

    companion object {
        fun classify(
            serverConnected: Boolean,
            nodeAvailable: Boolean?,
            pingResults: Collection<Boolean>
        ): WatchObservation {
            if (!serverConnected) return SERVER_UNREACHABLE
            if (nodeAvailable == null) return AVAILABILITY_UNKNOWN
            val reachable = pingResults.any { it }
            return when (nodeAvailable) {
                true -> when {
                    reachable -> ONLINE_REACHABLE
                    pingResults.isEmpty() -> ONLINE_PING_UNKNOWN
                    else -> ONLINE_PING_FAILED
                }
                false -> when {
                    reachable -> OFFLINE_REACHABLE
                    pingResults.isEmpty() -> OFFLINE_PING_UNKNOWN
                    else -> OFFLINE_PING_FAILED
                }
            }
        }
    }
}
