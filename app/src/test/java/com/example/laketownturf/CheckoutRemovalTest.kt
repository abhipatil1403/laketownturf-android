package com.example.laketownturf

import com.example.laketownturf.service.*
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckoutRemovalTest {
    @Test fun removedTaskReleases() = assertEquals(RemovalAction.RELEASE, removalAction(30000, true, false))
    @Test fun upiHandoffKeepsReservation() = assertEquals(RemovalAction.RECHECK, removalAction(30000, true, true))
    @Test fun unknownTaskIsNotAbandoned() = assertEquals(RemovalAction.RECHECK, removalAction(30000, true, null))
    @Test fun signedOutOrSwitchedAccountStops() = assertEquals(RemovalAction.STOP, removalAction(30000, false, false))
    @Test fun expiredWatchStops() = assertEquals(RemovalAction.STOP, removalAction(CHECKOUT_WINDOW_MS, true, false))
}
