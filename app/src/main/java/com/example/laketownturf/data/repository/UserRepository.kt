package com.example.laketownturf.data.repository

import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import com.example.laketownturf.data.model.User
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Repository for Firestore user document operations.
 * All user CRUD goes through this class.
 */
class UserRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val usersCollection = firestore.collection("users")

    /**
     * Creates a new user document in Firestore.
     * The document ID is the user's UID from Firebase Auth.
     */
    suspend fun createUser(user: User): Result<Unit> {
        return try {
            val ref = usersCollection.document(user.uid)
            firestore.runTransaction { tx ->
                val old = tx.get(ref).toObject(User::class.java)
                if (old == null) tx.set(ref, user)
                else {
                    check(old.needsDetails() && !old.authDisabled)
                    tx.update(ref, mapOf("name" to user.name, "phone" to user.phone,
                        "flatNo" to user.flatNo, "address" to user.address, "type" to user.type,
                        "profileReset" to false, "status" to "pending"))
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches a user document by UID (one-shot read).
     */
    suspend fun getUser(uid: String, source: Source = Source.DEFAULT): Result<User?> {
        return try {
            val snapshot = usersCollection.document(uid).get(source).await()
            val user = snapshot.toObject(User::class.java)
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Observes a user document in real-time via Firestore snapshot listener.
     * Emits updated User objects whenever the document changes.
     */
    fun observeUser(uid: String): Flow<User?> = callbackFlow {
        var registration: ListenerRegistration? = null
        registration = usersCollection.document(uid)
            .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    // PERMISSION_DENIED happens naturally on logout.
                    // Close silently instead of propagating a fatal crash.
                    close()
                    return@addSnapshotListener
                }
                if (snapshot?.metadata?.isFromCache == true && !snapshot.exists()) return@addSnapshotListener
                val user = snapshot?.toObject(User::class.java)
                if (snapshot?.metadata?.isFromCache == true && user?.authDisabled == true) return@addSnapshotListener
                trySend(user)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Updates specific fields of a user document.
     *
     * @param uid The user's UID
     * @param fields Map of field names to their new values
     */
    suspend fun updateUser(uid: String, fields: Map<String, Any>): Result<Unit> {
        return try {
            usersCollection.document(uid).update(fields).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Checks if a user document exists for the given UID.
     */
    suspend fun userExists(uid: String): Boolean {
        return try {
            val snapshot = usersCollection.document(uid).get().await()
            snapshot.exists()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Updates the FCM token for a user.
     */
    suspend fun updateFcmToken(uid: String, token: String): Result<Unit> {
        return updateUser(uid, mapOf("fcmToken" to token))
    }

    /** Register an opted-in user who has not completed a users/{uid} profile yet. */
    suspend fun registerProfileReminderTarget(uid: String, token: String): Result<Unit> {
        return try {
            val ref = firestore.collection("profile_reminder_targets").document(uid)
            firestore.runTransaction { transaction ->
                val existing = transaction.get(ref)
                if (existing.exists()) {
                    transaction.update(ref, "fcmToken", token)
                } else {
                    transaction.set(ref, mapOf(
                        "uid" to uid,
                        "fcmToken" to token,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ))
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearProfileReminderTarget(uid: String): Result<Unit> {
        return try {
            firestore.collection("profile_reminder_targets").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Adds a player to the user's savedPlayers list.
     */
    suspend fun addSavedPlayer(uid: String, player: com.example.laketownturf.data.model.Player): Result<Unit> {
        return try {
            usersCollection.document(uid).update("savedPlayers", com.google.firebase.firestore.FieldValue.arrayUnion(player)).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Removes a player from the user's savedPlayers list.
     */
    suspend fun removeSavedPlayer(uid: String, player: com.example.laketownturf.data.model.Player): Result<Unit> {
        return try {
            usersCollection.document(uid).update("savedPlayers", com.google.firebase.firestore.FieldValue.arrayRemove(player)).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeActiveUsers(): Flow<List<User>> = kotlinx.coroutines.flow.flow {
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return@flow
        val directory = try {
            val rows = com.example.laketownturf.data.api.ApiClient.memberRequest("directory", expectedUid = uid)
                .getJSONArray("players")
            List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                User(name = row.getString("name"), flatNo = row.getString("flatNo"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid == uid) emit(directory)
    }
}
