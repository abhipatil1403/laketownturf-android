package com.example.laketownturf.utils

import com.example.laketownturf.data.model.Booking

object SharedBookingState {
    var pendingRebookData: Booking? = null
        get() = field?.takeIf { it.uid == com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }
}
