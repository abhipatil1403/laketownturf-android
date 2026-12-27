package com.example.laketownturf.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalDate

data class SlotWindow(val start: String = "", val end: String = "")

data class WeeklySchedule(
    val weekdayPrice: Double = 200.0,
    val weekendPrice: Double = 300.0,
    val days: Map<String, List<SlotWindow>> = emptyMap()
) {
    fun slots(date: LocalDate): List<com.example.laketownturf.data.model.Slot> {
        val weekend = date.dayOfWeek.value >= 6
        val day = (date.dayOfWeek.value % 7).toString()
        val windows = days[day] ?: if (days.isEmpty()) {
            (if (weekend) listOf(7,8,9,10,16,17,18,19) else listOf(19)).map {
                SlotWindow(java.time.LocalTime.of(it,0).toString(), java.time.LocalTime.of(it+1,0).toString())
            }
        } else emptyList()
        return windows.sortedBy { it.start }.map {
            com.example.laketownturf.data.model.Slot(slotId = "$date-${it.start}", date = date.toString(),
                startTime = it.start, endTime = it.end, price = if (weekend) weekendPrice else weekdayPrice)
        }
    }
}

data class DateSchedule(
    val kind: String = "special",
    val message: String = "",
    val slots: List<SlotWindow> = emptyList()
)

data class AppSettings(
    val streakDays: Map<String, Boolean> = emptyMap(),
    val dateOverrides: Map<String, DateSchedule> = emptyMap(),
    val schedule: WeeklySchedule = WeeklySchedule(),
    val closedDays: List<Long> = listOf(1L),
    val pricing: com.example.laketownturf.data.model.Pricing = com.example.laketownturf.data.model.Pricing(),
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val maintenanceStartDate: String = "",
    val maintenanceEndDate: String = "",
    val officePhone: String = "",
    val officeEmail: String = ""
) {
    fun scheduleFor(date: LocalDate): WeeklySchedule {
        val custom = dateOverrides[date.toString()] ?: return schedule
        return schedule.copy(days = mapOf((date.dayOfWeek.value % 7).toString() to custom.slots))
    }

    fun isClosed(date: LocalDate): Boolean {
        dateOverrides[date.toString()]?.let { return it.slots.isEmpty() }
        return (date.dayOfWeek.value % 7).toLong() in closedDays || schedule.slots(date).isEmpty()
    }

    fun isMaintenanceActiveForDate(date: LocalDate): Boolean {
        if (!maintenanceMode) return false
        
        if (maintenanceStartDate.isNotBlank() && maintenanceEndDate.isNotBlank()) {
            try {
                val start = LocalDate.parse(maintenanceStartDate)
                val end = LocalDate.parse(maintenanceEndDate)
                // If date is within range, it's active
                return !date.isBefore(start) && !date.isAfter(end)
            } catch (e: Exception) {
                // If parsing fails, fall back to global toggle
                return true
            }
        }
        
        // If no dates are set but toggle is true, it's globally active
        return true
    }
}

class SettingsRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeSettings(): Flow<AppSettings> = callbackFlow {
        val registration = firestore.collection("settings").document("general")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // PERMISSION_DENIED happens normally on logout (auth token revoked).
                    // Emit default settings and close silently instead of crashing.
                    trySend(AppSettings())
                    close()
                    return@addSnapshotListener
                }
                
                if (snapshot != null && snapshot.exists()) {
                    val settings = snapshot.toObject(AppSettings::class.java) ?: AppSettings()
                    val rates = settings.pricing
                    if (rates.gatewayPercent * (100 + rates.gstPercent) >= 10000) {
                        trySend(settings.copy(pricing = com.example.laketownturf.data.model.Pricing(),
                            maintenanceMode = true, maintenanceStartDate = "", maintenanceEndDate = "",
                            maintenanceMessage = "Pricing is unavailable. Please contact the office."))
                    } else trySend(settings)
                } else {
                    trySend(AppSettings())
                }
            }
            
        awaitClose { registration.remove() }
    }
}
