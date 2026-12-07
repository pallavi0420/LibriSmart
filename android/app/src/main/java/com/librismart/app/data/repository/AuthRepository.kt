package com.librismart.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.datastore.UserPreferencesManager
import com.librismart.app.core.firebase.FirestoreSeeder
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.AuthApiService
import com.librismart.app.data.remote.dto.LibrarianProfileDto
import com.librismart.app.data.remote.dto.LibrarianRegisterRequestDto
import com.librismart.app.data.remote.dto.MessageResponseDto
import com.librismart.app.data.remote.dto.StudentProfileDto
import com.librismart.app.data.remote.dto.StudentRegisterRequestDto
import com.librismart.app.data.remote.dto.TokenResponseDto
import com.librismart.app.data.remote.dto.UserProfileResponseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

class AuthRepository(
    @Suppress("UNUSED_PARAMETER") authApiService: AuthApiService? = null,
    private val preferencesManager: UserPreferencesManager
) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    val userRoleFlow: Flow<String?> = preferencesManager.userRoleFlow
    val fullNameFlow: Flow<String?> = preferencesManager.fullNameFlow
    val isLoggedInFlow: Flow<Boolean> = preferencesManager.isLoggedInFlow

    suspend fun login(email: String, password: String): NetworkResult<TokenResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val cleanEmail = email.trim()
                val result = auth.signInWithEmailAndPassword(cleanEmail, password).await()
                val firebaseUser = result.user
                    ?: return@withContext NetworkResult.Error("Authentication failed. Please try again.")

                val uid = firebaseUser.uid
                val userDoc = db.collection("users").document(uid).get().await()

                val role = userDoc.getString("role") ?: "STUDENT"
                val fullName = userDoc.getString("fullName")
                    ?: firebaseUser.displayName
                    ?: cleanEmail.substringBefore("@")
                val resolvedEmail = userDoc.getString("email") ?: firebaseUser.email ?: cleanEmail

                if (!userDoc.exists()) {
                    db.collection("users").document(uid).set(
                        mapOf(
                            "userId" to uid,
                            "email" to resolvedEmail,
                            "role" to role,
                            "fullName" to fullName,
                            "isActive" to true,
                            "studentIdNumber" to "STU-${uid.take(6).uppercase()}",
                            "department" to "General",
                            "batchYear" to 2026,
                            "maxBorrowLimit" to 3,
                            "isSuspended" to false,
                            "createdAt" to Instant.now().toString()
                        )
                    ).await()
                }

                FirestoreSeeder.seedIfNeeded(db)

                val tokenData = TokenResponseDto(
                    accessToken = uid,
                    refreshToken = uid,
                    role = role,
                    userId = uid,
                    email = resolvedEmail,
                    fullName = fullName
                )
                preferencesManager.saveAuthSession(
                    accessToken = tokenData.accessToken,
                    refreshToken = tokenData.refreshToken,
                    role = tokenData.role,
                    userId = tokenData.userId,
                    email = tokenData.email,
                    fullName = tokenData.fullName
                )
                NetworkResult.Success(tokenData)
            } catch (e: Exception) {
                NetworkResult.Error(e.localizedMessage ?: "Invalid email or password.")
            }
        }
    }

    suspend fun registerStudent(request: StudentRegisterRequestDto): NetworkResult<TokenResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val cleanEmail = request.email.trim()
                val result = auth.createUserWithEmailAndPassword(cleanEmail, request.password).await()
                val firebaseUser = result.user
                    ?: return@withContext NetworkResult.Error("Registration failed. Please try again.")

                val uid = firebaseUser.uid
                val now = Instant.now().toString()
                val userData = hashMapOf<String, Any?>(
                    "userId" to uid,
                    "email" to cleanEmail,
                    "role" to "STUDENT",
                    "fullName" to request.fullName.trim(),
                    "isActive" to true,
                    "studentIdNumber" to request.studentIdNumber.trim(),
                    "department" to request.department.trim(),
                    "batchYear" to request.batchYear,
                    "phoneNumber" to request.phoneNumber?.trim(),
                    "maxBorrowLimit" to 3,
                    "isSuspended" to false,
                    "createdAt" to now
                )
                db.collection("users").document(uid).set(userData).await()

                // Welcome notification
                val notifId = UUID.randomUUID().toString()
                db.collection("notifications").document(notifId).set(
                    mapOf(
                        "id" to notifId,
                        "userId" to uid,
                        "title" to "Welcome to LibriSmart!",
                        "body" to "Your digital library account is active. Browse books or reserve a study desk anytime.",
                        "category" to "SYSTEM",
                        "isRead" to false,
                        "createdAt" to now
                    )
                ).await()

                FirestoreSeeder.seedIfNeeded(db)

                val tokenData = TokenResponseDto(
                    accessToken = uid,
                    refreshToken = uid,
                    role = "STUDENT",
                    userId = uid,
                    email = cleanEmail,
                    fullName = request.fullName.trim()
                )
                preferencesManager.saveAuthSession(
                    accessToken = tokenData.accessToken,
                    refreshToken = tokenData.refreshToken,
                    role = tokenData.role,
                    userId = tokenData.userId,
                    email = tokenData.email,
                    fullName = tokenData.fullName
                )
                NetworkResult.Success(tokenData)
            } catch (e: Exception) {
                NetworkResult.Error(e.localizedMessage ?: "Student registration failed.")
            }
        }
    }

    suspend fun registerLibrarian(request: LibrarianRegisterRequestDto): NetworkResult<TokenResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val cleanEmail = request.email.trim()
                val result = auth.createUserWithEmailAndPassword(cleanEmail, request.password).await()
                val firebaseUser = result.user
                    ?: return@withContext NetworkResult.Error("Registration failed. Please try again.")

                val uid = firebaseUser.uid
                val now = Instant.now().toString()
                val userData = hashMapOf<String, Any?>(
                    "userId" to uid,
                    "email" to cleanEmail,
                    "role" to "LIBRARIAN",
                    "fullName" to request.fullName.trim(),
                    "isActive" to true,
                    "staffIdNumber" to request.staffIdNumber.trim(),
                    "designation" to (request.designation?.trim() ?: "Librarian"),
                    "createdAt" to now
                )
                db.collection("users").document(uid).set(userData).await()

                FirestoreSeeder.seedIfNeeded(db)

                val tokenData = TokenResponseDto(
                    accessToken = uid,
                    refreshToken = uid,
                    role = "LIBRARIAN",
                    userId = uid,
                    email = cleanEmail,
                    fullName = request.fullName.trim()
                )
                preferencesManager.saveAuthSession(
                    accessToken = tokenData.accessToken,
                    refreshToken = tokenData.refreshToken,
                    role = tokenData.role,
                    userId = tokenData.userId,
                    email = tokenData.email,
                    fullName = tokenData.fullName
                )
                NetworkResult.Success(tokenData)
            } catch (e: Exception) {
                NetworkResult.Error(e.localizedMessage ?: "Librarian registration failed.")
            }
        }
    }

    suspend fun getProfile(): NetworkResult<UserProfileResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val doc = db.collection("users").document(uid).get().await()
                if (!doc.exists()) {
                    return@withContext NetworkResult.Error("User profile not found", 404)
                }

                val role = doc.getString("role") ?: "STUDENT"
                val fullName = doc.getString("fullName") ?: ""
                val email = doc.getString("email") ?: auth.currentUser?.email ?: ""
                val isActive = doc.getBoolean("isActive") ?: true

                val studentProfile = if (role.equals("STUDENT", ignoreCase = true)) {
                    val activeLoansSnap = db.collection("loans")
                        .whereEqualTo("studentUserId", uid)
                        .whereEqualTo("status", "ACTIVE")
                        .get()
                        .await()
                    StudentProfileDto(
                        studentIdNumber = doc.getString("studentIdNumber") ?: "",
                        fullName = fullName,
                        department = doc.getString("department") ?: "General",
                        batchYear = (doc.getLong("batchYear") ?: 2026L).toInt(),
                        phoneNumber = doc.getString("phoneNumber"),
                        maxBorrowLimit = (doc.getLong("maxBorrowLimit") ?: 3L).toInt(),
                        currentBorrowedCount = activeLoansSnap.size(),
                        isSuspended = doc.getBoolean("isSuspended") ?: false
                    )
                } else null

                val librarianProfile = if (role.equals("LIBRARIAN", ignoreCase = true)) {
                    LibrarianProfileDto(
                        staffIdNumber = doc.getString("staffIdNumber") ?: "",
                        fullName = fullName,
                        designation = doc.getString("designation") ?: "Librarian"
                    )
                } else null

                NetworkResult.Success(
                    UserProfileResponseDto(
                        userId = uid,
                        email = email,
                        role = role,
                        isActive = isActive,
                        fullName = fullName,
                        studentProfile = studentProfile,
                        librarianProfile = librarianProfile
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch profile: ${e.localizedMessage}")
            }
        }
    }

    suspend fun deleteAccount(): NetworkResult<MessageResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val user = auth.currentUser
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                db.collection("users").document(user.uid).delete().await()
                user.delete().await()
                preferencesManager.clearSession()
                NetworkResult.Success(MessageResponseDto("Account deleted successfully."))
            } catch (e: Exception) {
                NetworkResult.Error("Account deletion failed: ${e.localizedMessage}")
            }
        }
    }

    suspend fun logout() {
        try {
            auth.signOut()
        } catch (_: Exception) {
        }
        preferencesManager.clearSession()
    }
}
