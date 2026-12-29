package com.example.laketownturf.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FeedbackRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    suspend fun submit(category: String, message: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Please sign in to send feedback."))
        return try {
            val users = UserRepository(firestore)
            val profile = users.getUser(user.uid, com.google.firebase.firestore.Source.CACHE).getOrNull()
                ?: users.getUser(user.uid).getOrNull()
            check(auth.currentUser?.uid == user.uid) { "Please sign in again." }
            firestore.collection("feedback").add(
                mapOf(
                    "uid" to user.uid,
                    "name" to (profile?.name ?: user.displayName.orEmpty()),
                    "email" to (user.email ?: ""),
                    "flatNo" to (profile?.flatNo ?: ""),
                    "category" to category,
                    "message" to message.trim(),
                    "status" to "new",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
