package com.nick.matterdiag

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchObservationTest {
    @Test fun reachableOfflineIsSeparateFromPingFailure() {
        assertEquals(WatchObservation.OFFLINE_REACHABLE,
            WatchObservation.classify(true, false, listOf(false, true)))
        assertEquals(WatchObservation.OFFLINE_PING_FAILED,
            WatchObservation.classify(true, false, listOf(false, false)))
    }

    @Test fun absentPingIsNotFailedPing() {
        assertEquals(WatchObservation.OFFLINE_PING_UNKNOWN,
            WatchObservation.classify(true, false, emptyList()))
        assertEquals(WatchObservation.ONLINE_PING_UNKNOWN,
            WatchObservation.classify(true, true, emptyList()))
    }

    @Test fun unavailableControllerIsNotAnOfflineBulb() {
        assertEquals(WatchObservation.SERVER_UNREACHABLE,
            WatchObservation.classify(false, null, emptyList()))
        assertEquals(WatchObservation.AVAILABILITY_UNKNOWN,
            WatchObservation.classify(true, null, listOf(true)))
    }

    @Test fun onlineObservationPreservesPingEvidence() {
        assertEquals(WatchObservation.ONLINE_REACHABLE,
            WatchObservation.classify(true, true, listOf(true)))
        assertEquals(WatchObservation.ONLINE_PING_FAILED,
            WatchObservation.classify(true, true, listOf(false)))
    }
}
