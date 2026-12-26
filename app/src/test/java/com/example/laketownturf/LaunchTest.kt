package com.example.laketownturf

import com.example.laketownturf.data.model.UserStatus
import com.example.laketownturf.navigation.Routes
import com.example.laketownturf.navigation.profileRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchTest {
    @Test fun onlyActiveProfilesCanOpenPlayerScreens() {
        assertEquals(Routes.HOME, profileRoute(UserStatus.ACTIVE))
        assertEquals(Routes.PENDING, profileRoute(UserStatus.PENDING))
        assertEquals(Routes.PENDING, profileRoute(UserStatus.REJECTED))
        assertEquals(Routes.PENDING, profileRoute("unknown"))
        assertEquals(Routes.COMPLETE_PROFILE, profileRoute(null))
    }
}
