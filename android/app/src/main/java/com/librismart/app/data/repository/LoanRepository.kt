package com.librismart.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.LoanApiService
import com.librismart.app.data.remote.dto.BookLoanDto
import com.librismart.app.data.remote.dto.FinePaymentResponseDto
import com.librismart.app.data.remote.dto.FineRecordDto
import com.librismart.app.data.remote.dto.LoanRenewalResponseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

class LoanRepository(
    @Suppress("UNUSED_PARAMETER") loanApiService: LoanApiService? = null
) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getMyActiveLoans(): NetworkResult<List<BookLoanDto>> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val snap = db.collection("loans")
                    .whereEqualTo("studentUserId", uid)
                    .whereEqualTo("status", "ACTIVE")
                    .get()
                    .await()
                val items = snap.documents.mapNotNull { it.toLoanDto() }
                    .sortedBy { it.dueDate }
                NetworkResult.Success(items)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch active loans: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getMyHistory(): NetworkResult<List<BookLoanDto>> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val snap = db.collection("loans")
                    .whereEqualTo("studentUserId", uid)
                    .get()
                    .await()
                val items = snap.documents.mapNotNull { it.toLoanDto() }
                    .sortedByDescending { it.issueDate }
                NetworkResult.Success(items)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch borrowing history: ${e.localizedMessage}")
            }
        }
    }

    suspend fun renewLoan(loanId: String): NetworkResult<LoanRenewalResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val docRef = db.collection("loans").document(loanId)
                val doc = docRef.get().await()
                if (!doc.exists()) {
                    return@withContext NetworkResult.Error("Loan not found", 404)
                }
                val renewalCount = (doc.getLong("renewalCount") ?: 0L).toInt()
                val maxRenewals = (doc.getLong("maxRenewalsAllowed") ?: 2L).toInt()
                if (renewalCount >= maxRenewals) {
                    return@withContext NetworkResult.Error("Maximum renewals ($maxRenewals) reached for this book.")
                }

                val currentDue = LocalDate.parse((doc.getString("dueDate") ?: LocalDate.now().toString()).take(10))
                val newDue = currentDue.plusDays(7).toString()
                val nextCount = renewalCount + 1

                docRef.update(
                    mapOf(
                        "dueDate" to newDue,
                        "renewalCount" to nextCount
                    )
                ).await()

                NetworkResult.Success(
                    LoanRenewalResponseDto(
                        loanId = loanId,
                        newDueDate = newDue,
                        renewalCount = nextCount,
                        maxRenewalsAllowed = maxRenewals,
                        message = "Loan renewed for 7 days."
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to renew loan: ${e.localizedMessage}")
            }
        }
    }

    suspend fun listAllActiveLoans(
        studentIdNumber: String? = null,
        barcode: String? = null,
        overdueOnly: Boolean = false
    ): NetworkResult<List<BookLoanDto>> {
        return withContext(Dispatchers.IO) {
            try {
                val snap = db.collection("loans")
                    .whereEqualTo("status", "ACTIVE")
                    .get()
                    .await()
                val idFilter = studentIdNumber?.trim()?.lowercase().orEmpty()
                val barcodeFilter = barcode?.trim()?.lowercase().orEmpty()

                val items = snap.documents.mapNotNull { it.toLoanDto() }
                    .filter { loan ->
                        val matchesStudent = idFilter.isEmpty() ||
                            (loan.studentIdNumber?.lowercase()?.contains(idFilter) == true) ||
                            (loan.studentName?.lowercase()?.contains(idFilter) == true)
                        val matchesBarcode = barcodeFilter.isEmpty() ||
                            loan.barcode.lowercase().contains(barcodeFilter)
                        val matchesOverdue = !overdueOnly || loan.isOverdue
                        matchesStudent && matchesBarcode && matchesOverdue
                    }
                    .sortedBy { it.dueDate }
                NetworkResult.Success(items)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch active circulation loans: ${e.localizedMessage}")
            }
        }
    }

    suspend fun issueBook(
        studentIdOrEmail: String,
        barcode: String,
        durationDays: Int = 14
    ): NetworkResult<BookLoanDto> {
        return withContext(Dispatchers.IO) {
            try {
                val key = studentIdOrEmail.trim()
                val cleanBarcode = barcode.trim()

                // 1. Find student by email or studentIdNumber
                val usersSnap = db.collection("users").get().await()
                val studentDoc = usersSnap.documents.firstOrNull { d ->
                    d.getString("email")?.equals(key, ignoreCase = true) == true ||
                        d.getString("studentIdNumber")?.equals(key, ignoreCase = true) == true
                } ?: return@withContext NetworkResult.Error("No student found with ID or email '$key'.", 404)

                // 2. Find book copy by barcode
                val booksSnap = db.collection("books").get().await()
                var matchedBookDoc: DocumentSnapshot? = null
                var matchedCopyIndex = -1
                @Suppress("UNCHECKED_CAST")
                var matchedCopies: MutableList<MutableMap<String, Any?>> = mutableListOf()

                for (bookDoc in booksSnap.documents) {
                    @Suppress("UNCHECKED_CAST")
                    val copies = (bookDoc.get("copies") as? List<Map<String, Any?>>)
                        ?.map { it.toMutableMap() }
                        ?.toMutableList() ?: continue
                    val idx = copies.indexOfFirst {
                        (it["barcode"] as? String)?.equals(cleanBarcode, ignoreCase = true) == true
                    }
                    if (idx >= 0) {
                        matchedBookDoc = bookDoc
                        matchedCopyIndex = idx
                        matchedCopies = copies
                        break
                    }
                }

                if (matchedBookDoc == null || matchedCopyIndex < 0) {
                    return@withContext NetworkResult.Error("No book copy found with barcode '$cleanBarcode'.", 404)
                }

                val targetCopy = matchedCopies[matchedCopyIndex]
                val copyStatus = targetCopy["status"] as? String ?: "AVAILABLE"
                if (copyStatus != "AVAILABLE") {
                    return@withContext NetworkResult.Error("Copy '$cleanBarcode' is currently $copyStatus.")
                }

                // 3. Mark copy as ISSUED
                targetCopy["status"] = "ISSUED"
                matchedBookDoc.reference.update("copies", matchedCopies).await()

                // 4. Create loan document
                val loanId = UUID.randomUUID().toString()
                val issueDate = LocalDate.now().toString()
                val dueDate = LocalDate.now().plusDays(durationDays.toLong()).toString()
                val studentUid = studentDoc.getString("userId") ?: studentDoc.id
                val studentName = studentDoc.getString("fullName") ?: "Student"
                val studentIdNum = studentDoc.getString("studentIdNumber") ?: ""
                val bookTitle = matchedBookDoc.getString("title") ?: ""

                val loanMap = hashMapOf<String, Any?>(
                    "id" to loanId,
                    "bookCopyId" to (targetCopy["id"] as? String ?: ""),
                    "barcode" to (targetCopy["barcode"] as? String ?: cleanBarcode),
                    "bookId" to (matchedBookDoc.getString("id") ?: matchedBookDoc.id),
                    "bookTitle" to bookTitle,
                    "bookAuthor" to (matchedBookDoc.getString("author") ?: ""),
                    "coverImageUrl" to matchedBookDoc.getString("coverImageUrl"),
                    "shelfLocation" to matchedBookDoc.getString("shelfLocation"),
                    "studentUserId" to studentUid,
                    "studentName" to studentName,
                    "studentIdNumber" to studentIdNum,
                    "issueDate" to issueDate,
                    "dueDate" to dueDate,
                    "returnDate" to null,
                    "status" to "ACTIVE",
                    "renewalCount" to 0,
                    "maxRenewalsAllowed" to 2
                )
                db.collection("loans").document(loanId).set(loanMap).await()

                // 5. Notify student
                val notifId = UUID.randomUUID().toString()
                db.collection("notifications").document(notifId).set(
                    mapOf(
                        "id" to notifId,
                        "userId" to studentUid,
                        "title" to "Book Issued: $bookTitle",
                        "body" to "Barcode $cleanBarcode issued. Due back on $dueDate.",
                        "category" to "LOAN",
                        "isRead" to false,
                        "createdAt" to Instant.now().toString()
                    )
                ).await()

                val created = db.collection("loans").document(loanId).get().await().toLoanDto()
                    ?: return@withContext NetworkResult.Error("Failed to read created loan")
                NetworkResult.Success(created)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to issue book: ${e.localizedMessage}")
            }
        }
    }

    suspend fun returnBook(
        barcode: String,
        conditionNotes: String? = null,
        markAsDamaged: Boolean = false
    ): NetworkResult<BookLoanDto> {
        return withContext(Dispatchers.IO) {
            try {
                val cleanBarcode = barcode.trim()
                val loanSnap = db.collection("loans")
                    .whereEqualTo("barcode", cleanBarcode)
                    .whereEqualTo("status", "ACTIVE")
                    .get()
                    .await()
                val loanDoc = loanSnap.documents.firstOrNull()
                    ?: return@withContext NetworkResult.Error("No active loan found for barcode '$cleanBarcode'.", 404)

                val returnDate = LocalDate.now()
                val dueDate = LocalDate.parse((loanDoc.getString("dueDate") ?: returnDate.toString()).take(10))
                val daysOverdue = ChronoUnit.DAYS.between(dueDate, returnDate).toInt().coerceAtLeast(0)
                val fineCents = daysOverdue * 1000

                loanDoc.reference.update(
                    mapOf(
                        "status" to "RETURNED",
                        "returnDate" to returnDate.toString()
                    )
                ).await()

                // Restore copy status in books
                val bookId = loanDoc.getString("bookId")
                if (!bookId.isNullOrBlank()) {
                    val bookRef = db.collection("books").document(bookId)
                    val bookDoc = bookRef.get().await()
                    if (bookDoc.exists()) {
                        @Suppress("UNCHECKED_CAST")
                        val copies = (bookDoc.get("copies") as? List<Map<String, Any?>>)
                            ?.map { it.toMutableMap() }
                            ?.toMutableList() ?: mutableListOf()
                        val idx = copies.indexOfFirst {
                            (it["barcode"] as? String)?.equals(cleanBarcode, ignoreCase = true) == true
                        }
                        if (idx >= 0) {
                            copies[idx]["status"] = if (markAsDamaged) "DAMAGED" else "AVAILABLE"
                            if (!conditionNotes.isNullOrBlank()) {
                                copies[idx]["conditionNotes"] = conditionNotes.trim()
                            }
                            bookRef.update("copies", copies).await()
                        }
                    }
                }

                // Create fine record if overdue
                if (fineCents > 0) {
                    val fineId = UUID.randomUUID().toString()
                    db.collection("fines").document(fineId).set(
                        mapOf(
                            "id" to fineId,
                            "loanId" to (loanDoc.getString("id") ?: loanDoc.id),
                            "studentUserId" to (loanDoc.getString("studentUserId") ?: ""),
                            "bookTitle" to (loanDoc.getString("bookTitle") ?: ""),
                            "amountCents" to fineCents,
                            "daysOverdue" to daysOverdue,
                            "status" to "UNPAID",
                            "waiverReason" to null,
                            "createdAt" to Instant.now().toString()
                        )
                    ).await()
                }

                val updated = loanDoc.reference.get().await().toLoanDto()
                    ?: return@withContext NetworkResult.Error("Failed to read updated loan")
                NetworkResult.Success(updated)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to return book: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getMyFines(): NetworkResult<List<FineRecordDto>> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val snap = db.collection("fines")
                    .whereEqualTo("studentUserId", uid)
                    .get()
                    .await()
                val items = snap.documents.map { doc ->
                    val cents = (doc.getLong("amountCents") ?: 0L).toInt()
                    FineRecordDto(
                        id = doc.getString("id") ?: doc.id,
                        loanId = doc.getString("loanId") ?: "",
                        bookTitle = doc.getString("bookTitle") ?: "",
                        amountCents = cents,
                        amountDisplay = "₹${"%.2f".format(cents / 100.0)}",
                        daysOverdue = (doc.getLong("daysOverdue") ?: 0L).toInt(),
                        status = doc.getString("status") ?: "UNPAID",
                        waiverReason = doc.getString("waiverReason"),
                        createdAt = doc.getString("createdAt") ?: ""
                    )
                }.sortedByDescending { it.createdAt }
                NetworkResult.Success(items)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch student fines: ${e.localizedMessage}")
            }
        }
    }

    suspend fun settleFineOffline(
        fineId: String,
        amountCents: Int,
        paymentMethod: String = "CASH_OFFLINE"
    ): NetworkResult<FinePaymentResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                val docRef = db.collection("fines").document(fineId)
                val doc = docRef.get().await()
                if (!doc.exists()) {
                    return@withContext NetworkResult.Error("Fine record not found", 404)
                }
                val totalCents = (doc.getLong("amountCents") ?: 0L).toInt()
                val remaining = (totalCents - amountCents).coerceAtLeast(0)
                val status = if (remaining == 0) "PAID" else "PARTIAL"
                val receipt = "RCP-${(100000..999999).random()}"
                val now = Instant.now().toString()

                docRef.update(
                    mapOf(
                        "status" to status,
                        "amountCents" to remaining,
                        "paidAt" to now,
                        "receiptNumber" to receipt,
                        "paymentMethod" to paymentMethod
                    )
                ).await()

                NetworkResult.Success(
                    FinePaymentResponseDto(
                        id = UUID.randomUUID().toString(),
                        fineRecordId = fineId,
                        amountPaidCents = amountCents,
                        receiptNumber = receipt,
                        paymentDate = now,
                        remainingFineCents = remaining,
                        status = status
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to record payment: ${e.localizedMessage}")
            }
        }
    }

    private fun DocumentSnapshot.toLoanDto(): BookLoanDto? {
        if (!exists()) return null
        val status = getString("status") ?: "ACTIVE"
        val dueStr = getString("dueDate") ?: LocalDate.now().toString()
        val daysOverdue = if (status == "ACTIVE") {
            runCatching {
                ChronoUnit.DAYS.between(LocalDate.parse(dueStr.take(10)), LocalDate.now()).toInt().coerceAtLeast(0)
            }.getOrDefault(0)
        } else 0
        return BookLoanDto(
            id = getString("id") ?: id,
            bookCopyId = getString("bookCopyId") ?: "",
            barcode = getString("barcode") ?: "",
            bookId = getString("bookId") ?: "",
            bookTitle = getString("bookTitle") ?: "",
            bookAuthor = getString("bookAuthor") ?: "",
            coverImageUrl = getString("coverImageUrl"),
            shelfLocation = getString("shelfLocation"),
            studentUserId = getString("studentUserId") ?: "",
            studentName = getString("studentName"),
            studentIdNumber = getString("studentIdNumber"),
            issueDate = getString("issueDate") ?: "",
            dueDate = dueStr,
            returnDate = getString("returnDate"),
            status = status,
            renewalCount = (getLong("renewalCount") ?: 0L).toInt(),
            maxRenewalsAllowed = (getLong("maxRenewalsAllowed") ?: 2L).toInt(),
            isOverdue = daysOverdue > 0,
            daysOverdue = daysOverdue,
            fineAmountCents = daysOverdue * 1000
        )
    }
}
