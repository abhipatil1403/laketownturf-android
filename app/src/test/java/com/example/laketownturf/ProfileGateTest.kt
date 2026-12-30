package com.example.laketownturf

import com.example.laketownturf.data.model.User
import org.junit.Assert.*
import org.junit.Test

class ProfileGateTest {
    @Test fun resetOrLegacyBlankProfilesRequireDetails() {
        assertTrue(User(name = "Member", profileReset = true).needsDetails())
        assertTrue(User(name = " ", phone = "").needsDetails())
    }

    @Test fun completedPendingProfileDoesNotLoop() {
        assertFalse(User(name = "Member", phone = "9999999999", status = "pending").needsDetails())
    }
}
