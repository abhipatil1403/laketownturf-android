package com.example.laketownturf.service

internal const val CHECKOUT_WINDOW_MS = 16 * 60 * 1000L
internal enum class RemovalAction { STOP, RECHECK, RELEASE }

// A task stays in Recents during a UPI handoff, screen lock or ordinary backgrounding.
// A failed task lookup is not evidence of abandonment.
internal fun removalAction(ageMs: Long, sameUser: Boolean, taskPresent: Boolean?): RemovalAction = when {
    !sameUser || ageMs !in 0 until CHECKOUT_WINDOW_MS -> RemovalAction.STOP
    taskPresent == false -> RemovalAction.RELEASE
    else -> RemovalAction.RECHECK
}
