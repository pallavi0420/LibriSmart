package com.librismart.app.presentation.librarian.students

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.core.theme.AlertError
import com.librismart.app.core.theme.AlertSuccess
import com.librismart.app.core.theme.NavyPrimary
import com.librismart.app.core.theme.SageGreen
import com.librismart.app.core.theme.libriSmartTextFieldColors
import com.librismart.app.data.remote.dto.FineRecordDto
import com.librismart.app.data.repository.LoanRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class StudentDirectoryItem(
    val userId: String,
    val fullName: String,
    val email: String,
    val studentIdNumber: String,
    val department: String,
    val batchYear: Int,
    val maxBorrowLimit: Int,
    val activeLoansCount: Int,
    val isSuspended: Boolean,
    val unpaidFines: List<FineRecordDto>
) {
    val totalUnpaidCents: Int get() = unpaidFines.sumOf { it.amountCents }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDirectoryScreen(
    loanRepository: LoanRepository,
    onNavigateBack: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var students by remember { mutableStateOf<List<StudentDirectoryItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyWithFines by remember { mutableStateOf(false) }

    suspend fun loadDirectory() {
        isLoading = true
        errorMessage = null
        try {
            val usersSnap = db.collection("users").whereEqualTo("role", "STUDENT").get().await()
            val loansSnap = db.collection("loans").whereEqualTo("status", "ACTIVE").get().await()
            val finesSnap = db.collection("fines").whereEqualTo("status", "UNPAID").get().await()

            val activeLoansByUser = loansSnap.documents.groupBy { it.getString("studentUserId") ?: "" }
            val finesByUser = finesSnap.documents.groupBy { it.getString("studentUserId") ?: "" }

            students = usersSnap.documents.map { doc ->
                val uid = doc.getString("userId") ?: doc.id
                val userFines = (finesByUser[uid] ?: emptyList()).map { f ->
                    val cents = (f.getLong("amountCents") ?: 0L).toInt()
                    FineRecordDto(
                        id = f.getString("id") ?: f.id,
                        loanId = f.getString("loanId") ?: "",
                        bookTitle = f.getString("bookTitle") ?: "Overdue Book",
                        amountCents = cents,
                        amountDisplay = "₹${"%.2f".format(cents / 100.0)}",
                        daysOverdue = (f.getLong("daysOverdue") ?: 0L).toInt(),
                        status = f.getString("status") ?: "UNPAID",
                        waiverReason = f.getString("waiverReason"),
                        createdAt = f.getString("createdAt") ?: ""
                    )
                }
                StudentDirectoryItem(
                    userId = uid,
                    fullName = doc.getString("fullName") ?: "Student",
                    email = doc.getString("email") ?: "",
                    studentIdNumber = doc.getString("studentIdNumber") ?: "N/A",
                    department = doc.getString("department") ?: "General",
                    batchYear = (doc.getLong("batchYear") ?: 2026L).toInt(),
                    maxBorrowLimit = (doc.getLong("maxBorrowLimit") ?: 3L).toInt(),
                    activeLoansCount = (activeLoansByUser[uid] ?: emptyList()).size,
                    isSuspended = doc.getBoolean("isSuspended") ?: false,
                    unpaidFines = userFines
                )
            }.sortedBy { it.fullName.lowercase() }
        } catch (e: Exception) {
            errorMessage = "Failed to load student directory: ${e.localizedMessage}"
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadDirectory()
    }

    val filtered = remember(students, searchQuery, onlyWithFines) {
        val q = searchQuery.trim().lowercase()
        students.filter { s ->
            val matchesSearch = q.isEmpty() ||
                s.fullName.lowercase().contains(q) ||
                s.studentIdNumber.lowercase().contains(q) ||
                s.email.lowercase().contains(q) ||
                s.department.lowercase().contains(q)
            val matchesFines = !onlyWithFines || s.unpaidFines.isNotEmpty()
            matchesSearch && matchesFines
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Student Directory & Fines",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { loadDirectory() } }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NavyPrimary)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by name, ID, email, or department...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = libriSmartTextFieldColors()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onlyWithFines,
                    onClick = { onlyWithFines = false },
                    label = { Text("All Students (${students.size})") }
                )
                FilterChip(
                    selected = onlyWithFines,
                    onClick = { onlyWithFines = true },
                    label = { Text("With Unpaid Fines (${students.count { it.unpaidFines.isNotEmpty() }})") }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NavyPrimary)
                    }
                }
                errorMessage != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = errorMessage ?: "Error", color = AlertError)
                    }
                }
                filtered.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No matching students found",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.userId }) { student ->
                            StudentDirectoryCard(
                                student = student,
                                onUpdateBorrowLimit = { newLimit ->
                                    scope.launch {
                                        try {
                                            db.collection("users").document(student.userId)
                                                .update("maxBorrowLimit", newLimit)
                                                .await()
                                            loadDirectory()
                                            snackbarHostState.showSnackbar("Borrow limit updated to $newLimit for ${student.fullName}")
                                        } catch (e: Exception) {
                                            snackbarHostState.showSnackbar("Failed to update limit: ${e.localizedMessage}")
                                        }
                                    }
                                },
                                onSettleFine = { fine ->
                                    scope.launch {
                                        when (val res = loanRepository.settleFineOffline(fine.id, fine.amountCents)) {
                                            is NetworkResult.Success -> {
                                                loadDirectory()
                                                snackbarHostState.showSnackbar("Payment recorded (Receipt ${res.data.receiptNumber})")
                                            }
                                            is NetworkResult.Error -> {
                                                snackbarHostState.showSnackbar(res.message)
                                            }
                                            is NetworkResult.Loading -> {}
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentDirectoryCard(
    student: StudentDirectoryItem,
    onUpdateBorrowLimit: (Int) -> Unit,
    onSettleFine: (FineRecordDto) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = student.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )
                    Text(
                        text = "${student.studentIdNumber} • ${student.department} (${student.batchYear})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = student.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (student.totalUnpaidCents > 0) AlertError.copy(alpha = 0.12f) else AlertSuccess.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = if (student.totalUnpaidCents > 0) {
                            "Due ₹${"%.2f".format(student.totalUnpaidCents / 100.0)}"
                        } else {
                            "Clear"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (student.totalUnpaidCents > 0) AlertError else AlertSuccess,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Active Loans: ${student.activeLoansCount} / ${student.maxBorrowLimit}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onUpdateBorrowLimit((student.maxBorrowLimit - 1).coerceAtLeast(1)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("-1 Limit", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onUpdateBorrowLimit((student.maxBorrowLimit + 1).coerceAtMost(10)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("+1 Limit", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (student.unpaidFines.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Unpaid Fines",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = AlertError
                )
                Spacer(modifier = Modifier.height(6.dp))
                student.unpaidFines.forEach { fine ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fine.bookTitle,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${fine.daysOverdue} days overdue • ${fine.amountDisplay}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onSettleFine(fine) },
                            colors = ButtonDefaults.buttonColors(containerColor = SageGreen),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mark Paid", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AlertSuccess,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "No pending fines",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
