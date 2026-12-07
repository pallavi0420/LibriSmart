package com.librismart.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.NotificationApiService
import com.librismart.app.data.remote.dto.MessageResponseDto
import com.librismart.app.data.remote.dto.NotificationDto
import com.librismart.app.data.remote.dto.NotificationMarkReadDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class NotificationRepository(
    @Suppress("UNUSED_PARAMETER") notificationApiService: NotificationApiService? = null
) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getNotifications(): NetworkResult<List<NotificationDto>> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val snap = db.collection("notifications")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()

                val items = snap.documents.map { doc ->
                    NotificationDto(
                        id = doc.getString("id") ?: doc.id,
                        userId = doc.getString("userId") ?: uid,
                        title = doc.getString("title") ?: "",
                        body = doc.getString("body") ?: "",
                        category = doc.getString("category") ?: "SYSTEM",
                        isRead = doc.getBoolean("isRead") ?: false,
                        createdAt = doc.getString("createdAt") ?: ""
                    )
                }.sortedByDescending { it.createdAt }

                NetworkResult.Success(items)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load notifications: ${e.localizedMessage}")
            }
        }
    }

    suspend fun markAsRead(notificationId: String): NetworkResult<NotificationMarkReadDto> {
        return withContext(Dispatchers.IO) {
            try {
                db.collection("notifications").document(notificationId)
                    .update("isRead", true)
                    .await()
                NetworkResult.Success(
                    NotificationMarkReadDto(
                        id = notificationId,
                        isRead = true,
                        message = "Marked as read"
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to update notification: ${e.localizedMessage}")
            }
        }
    }

    suspend fun markAllAsRead(): NetworkResult<MessageResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val snap = db.collection("notifications")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("isRead", false)
                    .get()
                    .await()

                if (!snap.isEmpty) {
                    val batch = db.batch()
                    for (doc in snap.documents) {
                        batch.update(doc.reference, "isRead", true)
                    }
                    batch.commit().await()
                }
                NetworkResult.Success(MessageResponseDto("All notifications marked as read."))
            } catch (e: Exception) {
                NetworkResult.Error("Failed to mark all as read: ${e.localizedMessage}")
            }
        }
    }
}
