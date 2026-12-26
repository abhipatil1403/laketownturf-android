package com.example.laketownturf

import com.example.laketownturf.navigation.readLocalSession
import kotlinx.coroutines.test.runTest
import com.example.laketownturf.data.model.UserStatus
import com.example.laketownturf.navigation.Routes
import com.example.laketownturf.navigation.profileRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchTest {
    @Test fun offlineStartupUsesOnlyTheCurrentPlayersCache() = runTest {
        assertEquals(Routes.SIGN_IN, readLocalSession(null) { error("No profile expected") }.route)
        val cached = readLocalSession("player") {
            assertEquals("player", it)
            UserStatus.ACTIVE
        }
        assertEquals(Routes.HOME, cached.route)
        assertEquals(Routes.PENDING, readLocalSession("player") { UserStatus.REJECTED }.route)
        assertNull(readLocalSession("player") { null }.route)
    }

    @Test fun onlyActiveProfilesCanOpenPlayerScreens() {
        assertEquals(Routes.HOME, profileRoute(UserStatus.ACTIVE))
        assertEquals(Routes.PENDING, profileRoute(UserStatus.PENDING))
        assertEquals(Routes.PENDING, profileRoute(UserStatus.REJECTED))
        assertEquals(Routes.PENDING, profileRoute("unknown"))
        assertEquals(Routes.COMPLETE_PROFILE, profileRoute(null))
    }
}
