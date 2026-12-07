package com.librismart.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.StudentApiService
import com.librismart.app.data.remote.dto.DigitalStudentCardDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.LocalDate

class StudentCardRepository(
    @Suppress("UNUSED_PARAMETER") studentApiService: StudentApiService? = null
) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getMyDigitalCard(): NetworkResult<DigitalStudentCardDto> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val userDoc = db.collection("users").document(uid).get().await()
                if (!userDoc.exists()) {
                    return@withContext NetworkResult.Error("Student profile not found", 404)
                }

                val activeLoans = db.collection("loans")
                    .whereEqualTo("studentUserId", uid)
                    .whereEqualTo("status", "ACTIVE")
                    .get()
                    .await()

                val unpaidFines = db.collection("fines")
                    .whereEqualTo("studentUserId", uid)
                    .whereEqualTo("status", "UNPAID")
                    .get()
                    .await()

                val unpaidCents = unpaidFines.documents.sumOf { (it.getLong("amountCents") ?: 0L).toInt() }
                val studentIdNumber = userDoc.getString("studentIdNumber") ?: "STU-${uid.take(6).uppercase()}"
                val batchYear = (userDoc.getLong("batchYear") ?: 2026L).toInt()
                val createdAt = userDoc.getString("createdAt")?.take(10) ?: LocalDate.now().toString()
                val isSuspended = userDoc.getBoolean("isSuspended") ?: false

                NetworkResult.Success(
                    DigitalStudentCardDto(
                        studentUserId = uid,
                        studentName = userDoc.getString("fullName") ?: "Student",
                        studentIdNumber = studentIdNumber,
                        email = userDoc.getString("email") ?: auth.currentUser?.email ?: "",
                        department = userDoc.getString("department") ?: "General",
                        batchYear = batchYear,
                        membershipStatus = if (isSuspended) "SUSPENDED" else "ACTIVE",
                        digitalCardBarcode = studentIdNumber,
                        digitalCardQr = "LIBRISMART-ID-$uid",
                        memberSince = createdAt,
                        validUntil = "${batchYear + 4}-06-30",
                        activeLoansCount = activeLoans.size(),
                        maxBorrowLimit = (userDoc.getLong("maxBorrowLimit") ?: 3L).toInt(),
                        unpaidFinesCents = unpaidCents
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load digital student card: ${e.localizedMessage}")
            }
        }
    }
}
