package com.librismart.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.firebase.FirestoreSeeder
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.AnalyticsApiService
import com.librismart.app.data.remote.dto.CategorySharePointDto
import com.librismart.app.data.remote.dto.DailyCirculationPointDto
import com.librismart.app.data.remote.dto.DashboardAnalyticsDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate

class AnalyticsRepository(
    @Suppress("UNUSED_PARAMETER") analyticsApiService: AnalyticsApiService? = null
) {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getDashboardAnalytics(): NetworkResult<DashboardAnalyticsDto> {
        return withContext(Dispatchers.IO) {
            try {
                FirestoreSeeder.seedIfNeeded(db)

                val usersSnap = db.collection("users").whereEqualTo("role", "STUDENT").get().await()
                val booksSnap = db.collection("books").get().await()
                val loansSnap = db.collection("loans").get().await()
                val finesSnap = db.collection("fines").get().await()
                val seatsSnap = db.collection("seats").get().await()
                val resSnap = db.collection("reservations")
                    .whereIn("status", listOf("PENDING_CHECKIN", "RESERVED", "CHECKED_IN"))
                    .get()
                    .await()

                var totalCopies = 0
                var availableCopies = 0
                var issuedCopies = 0
                val catCounts = mutableMapOf<String, Int>()

                for (book in booksSnap.documents) {
                    val catName = book.getString("categoryName") ?: "General"
                    catCounts[catName] = (catCounts[catName] ?: 0) + 1

                    @Suppress("UNCHECKED_CAST")
                    val copies = book.get("copies") as? List<Map<String, Any?>> ?: emptyList()
                    totalCopies += copies.size
                    availableCopies += copies.count { it["status"] == "AVAILABLE" }
                    issuedCopies += copies.count { it["status"] == "ISSUED" }
                }

                val today = LocalDate.now()
                val overdueLoans = loansSnap.documents.count { doc ->
                    doc.getString("status") == "ACTIVE" && runCatching {
                        LocalDate.parse((doc.getString("dueDate") ?: today.toString()).take(10)).isBefore(today)
                    }.getOrDefault(false)
                }

                var unpaidCents = 0
                var collectedCents = 0
                for (fine in finesSnap.documents) {
                    val cents = (fine.getLong("amountCents") ?: 0L).toInt()
                    if (fine.getString("status") == "PAID") {
                        collectedCents += cents
                    } else {
                        unpaidCents += cents
                    }
                }

                val totalSpots = seatsSnap.size()
                val occupiedSpots = resSnap.documents.count { it.getString("status") == "CHECKED_IN" }
                val reservedSpots = resSnap.documents.count {
                    it.getString("status") in listOf("PENDING_CHECKIN", "RESERVED")
                }
                val occupancyPct = if (totalSpots > 0) ((occupiedSpots + reservedSpots) * 100.0) / totalSpots else 0.0

                val trends = (6 downTo 0).map { offset ->
                    val d = today.minusDays(offset.toLong()).toString()
                    val issues = loansSnap.documents.count { it.getString("issueDate")?.take(10) == d }
                    val returns = loansSnap.documents.count { it.getString("returnDate")?.take(10) == d }
                    DailyCirculationPointDto(dateStr = d, issuesCount = issues, returnsCount = returns)
                }

                val categoryDistribution = catCounts.entries
                    .map { CategorySharePointDto(categoryName = it.key, booksCount = it.value) }
                    .sortedByDescending { it.booksCount }

                NetworkResult.Success(
                    DashboardAnalyticsDto(
                        totalStudents = usersSnap.size(),
                        totalBooks = booksSnap.size(),
                        totalCopies = totalCopies,
                        availableCopies = availableCopies,
                        issuedCopies = issuedCopies,
                        overdueLoans = overdueLoans,
                        totalFinesUnpaidCents = unpaidCents,
                        totalFinesCollectedCents = collectedCents,
                        totalStudySpots = totalSpots,
                        occupiedStudySpots = occupiedSpots,
                        reservedStudySpots = reservedSpots,
                        occupancyPercentage = occupancyPct,
                        circulationTrends = trends,
                        categoryDistribution = categoryDistribution,
                        generatedAt = Instant.now().toString()
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to retrieve library analytics: ${e.localizedMessage}")
            }
        }
    }
}
