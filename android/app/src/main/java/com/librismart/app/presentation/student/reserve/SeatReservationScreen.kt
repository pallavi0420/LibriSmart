package com.librismart.app.presentation.student.reserve

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.core.theme.AlertError
import com.librismart.app.core.theme.AlertSuccess
import com.librismart.app.core.theme.NavyPrimary
import com.librismart.app.core.theme.SageGreen
import com.librismart.app.core.theme.SeatAvailable
import com.librismart.app.core.theme.SeatMaintenance
import com.librismart.app.core.theme.SeatOccupied
import com.librismart.app.core.theme.SeatReserved
import com.librismart.app.data.remote.dto.FloorDto
import com.librismart.app.data.remote.dto.OccupancyDto
import com.librismart.app.data.remote.dto.SeatReservationDto
import com.librismart.app.data.remote.dto.StudyAreaDto
import com.librismart.app.data.remote.dto.StudySeatDto
import com.librismart.app.presentation.components.OccupancyGaugeCard
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Format ISO datetime strings into user-friendly 12-hour formatted time windows.
 * E.g., "Nov 24, 2:00 PM – 4:00 PM"
 */
fun formatTimeWindow(startTime: String?, endTime: String?): String {
    if (startTime.isNullOrBlank() || endTime.isNullOrBlank()) return "Active Time Slot"
    return try {
        val inputFormats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        )
        val cleanStart = startTime.removeSuffix("Z").take(19)
        val cleanEnd = endTime.removeSuffix("Z").take(19)

        var startDate: Date? = null
        var endDate: Date? = null

        for (fmt in inputFormats) {
            if (startDate == null) {
                try { startDate = fmt.parse(cleanStart) } catch (_: Exception) {}
            }
            if (endDate == null) {
                try { endDate = fmt.parse(cleanEnd) } catch (_: Exception) {}
            }
        }

        if (startDate != null && endDate != null) {
            val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
            val dateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
            "${dateFmt.format(startDate)}, ${timeFmt.format(startDate)} – ${timeFmt.format(endDate)}"
        } else {
            "${startTime.take(16).replace("T", " ")} – ${endTime.take(16).replace("T", " ")}"
        }
    } catch (_: Exception) {
        "${startTime.take(16).replace("T", " ")} – ${endTime.take(16).replace("T", " ")}"
    }
}

/**
 * Generate human-readable reservation time slot based on selected duration.
 * E.g., "Today • 3:15 PM – 5:15 PM (2 hrs)"
 */
fun getBookingTimeSlotString(durationHours: Int): String {
    val cal = Calendar.getInstance()
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    val startStr = timeFmt.format(cal.time)
    cal.add(Calendar.HOUR_OF_DAY, durationHours)
    val endStr = timeFmt.format(cal.time)
    val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    val dateStr = dateFmt.format(Date())
    return "$dateStr • $startStr – $endStr ($durationHours ${if (durationHours == 1) "hr" else "hrs"})"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeatReservationScreen(
    viewModel: SeatViewModel,
    onNavigateBack: () -> Unit,
    onScanQrClick: (reservationId: String, deskNumber: String) -> Unit = { _, _ -> }
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val occupancyState by viewModel.occupancyState.collectAsState()
    val floorsState by viewModel.floorsState.collectAsState()
    val selectedFloor by viewModel.selectedFloor.collectAsState()
    val selectedArea by viewModel.selectedArea.collectAsState()
    val seatMapState by viewModel.seatMapState.collectAsState()
    val myReservationsState by viewModel.myReservationsState.collectAsState()
    val selectedSeatForBooking by viewModel.selectedSeatForBooking.collectAsState()
    val bookingDurationHours by viewModel.bookingDurationHours.collectAsState()
    val isBooking by viewModel.isBooking.collectAsState()

    var viewingSeatDetails by remember { mutableStateOf<StudySeatDto?>(null) }
    var reservationToCancel by remember { mutableStateOf<SeatReservationDto?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Determine if the current student has an active reservation
    val activeReservation = (myReservationsState as? NetworkResult.Success)?.data?.firstOrNull {
        it.status == "PENDING_CHECKIN" || it.status == "CHECKED_IN"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Reserve Study Space",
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
                    IconButton(onClick = { viewModel.refreshAll() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NavyPrimary
                )
            )
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Tab Selection (Interactive Seat Map vs My Reservations)
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.EventSeat,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Interactive Seat Map",
                                    color = if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    )

                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            viewModel.loadMyReservations()
                        },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "My Bookings",
                                    color = if (selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                                )
                                if (activeReservation != null) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(AlertSuccess, CircleShape)
                                    )
                                }
                            }
                        }
                    )
                }

                when (selectedTab) {
                    0 -> InteractiveSeatMapTab(
                        occupancyState = occupancyState,
                        floorsState = floorsState,
                        selectedFloor = selectedFloor,
                        selectedArea = selectedArea,
                        seatMapState = seatMapState,
                        activeReservation = activeReservation,
                        onFloorSelect = { viewModel.selectFloor(it) },
                        onAreaSelect = { viewModel.selectArea(it) },
                        onSeatClick = { seat ->
                            if (seat.currentOccupancyState == "AVAILABLE") {
                                viewModel.selectSeatForBooking(seat)
                            } else {
                                viewingSeatDetails = seat
                            }
                        },
                        onScanQrClick = onScanQrClick,
                        onCancelActiveReservation = { res -> reservationToCancel = res },
                        onCheckOutClick = { resId ->
                            viewModel.checkOutEarly(resId) { success, msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        },
                        onRetry = { viewModel.refreshAll() }
                    )

                    1 -> MyReservationsTab(
                        myReservationsState = myReservationsState,
                        onScanQrClick = onScanQrClick,
                        onCheckOutClick = { resId ->
                            viewModel.checkOutEarly(resId) { success, msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        },
                        onCancelClick = { res -> reservationToCancel = res },
                        onRetry = { viewModel.loadMyReservations() }
                    )
                }
            }
        }
    }

    // 1. Booking Confirmation Dialog (Available Desk)
    selectedSeatForBooking?.let { seat ->
        AlertDialog(
            onDismissRequest = {
                if (!isBooking) viewModel.selectSeatForBooking(null)
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.EventSeat,
                    contentDescription = null,
                    tint = SageGreen,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Reserve Desk ${seat.seatNumber}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Area: ${selectedArea?.name ?: "Campus Study Zone"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Floor: ${selectedFloor?.floorName ?: "Main Library"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Noise Policy: ${selectedArea?.noisePolicy ?: "Quiet"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SageGreen,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Select Reservation Duration:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Duration Chips (1h, 2h, 3h, 4h) with high-contrast text
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3, 4).forEach { hours ->
                            FilterChip(
                                selected = bookingDurationHours == hours,
                                onClick = { viewModel.setBookingDurationHours(hours) },
                                label = { Text("${hours}h") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Prominent Reserved Time Window Preview (Feedback Item 5)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Reserved Time Slot",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = getBookingTimeSlotString(bookingDurationHours),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "• An authenticated check-in QR code will be generated upon confirmation.\n• You will have a 15-minute grace period to check in at the desk.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reserveSelectedSeat { success, msg ->
                            scope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    enabled = !isBooking
                ) {
                    if (isBooking) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Confirm Space Reservation", color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.selectSeatForBooking(null) },
                    enabled = !isBooking
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // 2. View Reserved / Occupied Desk Details Dialog (Feedback Items 2 & 5)
    viewingSeatDetails?.let { seat ->
        val isMySeat = (activeReservation != null && (activeReservation.seatId == seat.id || activeReservation.seatNumber == seat.seatNumber))

        AlertDialog(
            onDismissRequest = { viewingSeatDetails = null },
            icon = {
                Icon(
                    imageVector = if (isMySeat) Icons.Default.CheckCircle else Icons.Default.EventSeat,
                    contentDescription = null,
                    tint = when {
                        isMySeat -> SeatAvailable
                        seat.currentOccupancyState == "OCCUPIED" -> SeatOccupied
                        seat.currentOccupancyState == "RESERVED" -> SeatReserved
                        else -> SeatMaintenance
                    },
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = if (isMySeat) "Your Reserved Desk ${seat.seatNumber}" else "Desk ${seat.seatNumber} (${seat.currentOccupancyState})",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Area: ${selectedArea?.name ?: "Campus Study Zone"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Floor: ${selectedFloor?.floorName ?: "Floor"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Reserved Time Slot Details
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Reservation Slot Time",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (isMySeat) {
                                        formatTimeWindow(activeReservation?.startTime, activeReservation?.endTime)
                                    } else {
                                        formatTimeWindow(seat.reservationStartTime, seat.reservationEndTime)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isMySeat) {
                        Text(
                            text = if (activeReservation?.status == "PENDING_CHECKIN") {
                                "You have a pending check-in for this desk. You can scan the desk QR code or cancel your booking below."
                            } else {
                                "You are currently checked in to this desk."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (seat.currentOccupancyState == "MAINTENANCE") {
                        Text(
                            text = "This desk is currently under maintenance and unavailable. Please select an available desk highlighted in green.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "This desk is currently ${seat.currentOccupancyState.lowercase()} by another student. Please select an available desk highlighted in green.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (isMySeat && activeReservation?.status == "PENDING_CHECKIN") {
                    Button(
                        onClick = {
                            viewingSeatDetails = null
                            onScanQrClick(activeReservation.id, activeReservation.seatNumber)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SageGreen)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan Desk QR")
                    }
                } else if (isMySeat && activeReservation?.status == "CHECKED_IN") {
                    Button(
                        onClick = {
                            val id = activeReservation.id
                            viewingSeatDetails = null
                            viewModel.checkOutEarly(id) { _, msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Text("Check Out Early")
                    }
                } else {
                    Button(onClick = { viewingSeatDetails = null }) {
                        Text("Close")
                    }
                }
            },
            dismissButton = {
                if (isMySeat && activeReservation?.status == "PENDING_CHECKIN") {
                    TextButton(
                        onClick = {
                            val res = activeReservation
                            viewingSeatDetails = null
                            reservationToCancel = res
                        }
                    ) {
                        Text("Cancel Reservation", color = AlertError)
                    }
                } else if (isMySeat) {
                    TextButton(onClick = { viewingSeatDetails = null }) {
                        Text("Dismiss")
                    }
                }
            }
        )
    }

    // 3. Cancel Reservation Confirmation Dialog (Feedback Item 2)
    reservationToCancel?.let { res ->
        AlertDialog(
            onDismissRequest = { reservationToCancel = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Cancel,
                    contentDescription = null,
                    tint = AlertError,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(text = "Cancel Seat Reservation?", fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        text = "Are you sure you want to cancel your reservation for Study Desk ${res.seatNumber}?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Slot: ${formatTimeWindow(res.startTime, res.endTime)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "This desk will be immediately released so other students can reserve it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertError
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val resId = res.id
                        reservationToCancel = null
                        viewModel.cancelReservation(resId) { success, msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertError)
                ) {
                    Text("Yes, Cancel Reservation", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { reservationToCancel = null }) {
                    Text("Keep Booking")
                }
            }
        )
    }
}

@Composable
fun InteractiveSeatMapTab(
    occupancyState: NetworkResult<OccupancyDto>,
    floorsState: NetworkResult<List<FloorDto>>,
    selectedFloor: FloorDto?,
    selectedArea: StudyAreaDto?,
    seatMapState: NetworkResult<List<StudySeatDto>>,
    activeReservation: SeatReservationDto?,
    onFloorSelect: (FloorDto) -> Unit,
    onAreaSelect: (StudyAreaDto) -> Unit,
    onSeatClick: (StudySeatDto) -> Unit,
    onScanQrClick: (reservationId: String, deskNumber: String) -> Unit,
    onCancelActiveReservation: (SeatReservationDto) -> Unit,
    onCheckOutClick: (reservationId: String) -> Unit,
    onRetry: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Active User Reservation Banner (Feedback Item 2 & 5: Clear Visibility & One-Click Cancel)
        if (activeReservation != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (activeReservation.status == "CHECKED_IN") AlertSuccess.copy(alpha = 0.12f) else Color(0xFF1976D2).copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.5.dp, if (activeReservation.status == "CHECKED_IN") AlertSuccess else Color(0xFF1976D2))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.EventSeat,
                                    contentDescription = null,
                                    tint = if (activeReservation.status == "CHECKED_IN") AlertSuccess else Color(0xFF1976D2),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Your Active Desk: ${activeReservation.seatNumber}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = if (activeReservation.status == "CHECKED_IN") AlertSuccess else Color(0xFF1976D2),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (activeReservation.status == "CHECKED_IN") "CHECKED IN" else "RESERVED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formatTimeWindow(activeReservation.startTime, activeReservation.endTime),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (activeReservation.status == "PENDING_CHECKIN") {
                                Button(
                                    onClick = { onScanQrClick(activeReservation.id, activeReservation.seatNumber) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SageGreen)
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Check In", style = MaterialTheme.typography.labelMedium)
                                }

                                OutlinedButton(
                                    onClick = { onCancelActiveReservation(activeReservation) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertError),
                                    border = BorderStroke(1.dp, AlertError)
                                ) {
                                    Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel Booking", style = MaterialTheme.typography.labelMedium)
                                }
                            } else if (activeReservation.status == "CHECKED_IN") {
                                Button(
                                    onClick = { onCheckOutClick(activeReservation.id) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Check Out Early (Release Desk)")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. Live Occupancy Gauge Card
        item {
            if (occupancyState is NetworkResult.Success) {
                OccupancyGaugeCard(occupancy = occupancyState.data)
            }
        }

        // 2. Floor Selector Filter Chips (Feedback Item 3: High-Contrast Colors)
        item {
            Column {
                Text(
                    text = "Select Campus Library Floor",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (floorsState is NetworkResult.Success) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        floorsState.data.forEach { floor ->
                            val isSelected = selectedFloor?.id == floor.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { onFloorSelect(floor) },
                                label = {
                                    Text(
                                        text = "Floor ${floor.floorNumber}: ${floor.floorName}",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Layers,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. Study Area / Zone Selector Chips (High-Contrast Colors)
        item {
            selectedFloor?.let { floor ->
                if (floor.areas.isNotEmpty()) {
                    Column {
                        Text(
                            text = "Designated Study Zone",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            floor.areas.forEach { area ->
                                val isSelected = selectedArea?.id == area.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onAreaSelect(area) },
                                    label = {
                                        Text(
                                            text = "${area.name} (${area.availableSeatsCount}/${area.totalSeatsCount} Avail)",
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SageGreen,
                                        selectedLabelColor = Color.White,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Color Legend Bar
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendItem(color = SeatAvailable, label = "Available")
                    LegendItem(color = SeatOccupied, label = "Occupied")
                    LegendItem(color = SeatReserved, label = "Reserved")
                    LegendItem(color = SeatMaintenance, label = "Maintenance")
                }
            }
        }

        // 5. 2D Visual Seat Layout Grid
        item {
            Column {
                Text(
                    text = "Interactive Seating Layout (Tap any desk for details)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))

                when (seatMapState) {
                    is NetworkResult.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    is NetworkResult.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = seatMapState.message, color = AlertError)
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(onClick = onRetry) { Text("Retry") }
                            }
                        }
                    }

                    is NetworkResult.Success -> {
                        val seats = seatMapState.data
                        if (seats.isEmpty()) {
                            Text(
                                text = "No study spots configured for this zone.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            // Render 4-column 2D visual layout
                            val rows = (seats.size + 3) / 4
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                for (r in 0 until rows) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        for (c in 0 until 4) {
                                            val index = r * 4 + c
                                            if (index < seats.size) {
                                                val seat = seats[index]
                                                val isMySeat = (activeReservation != null && (activeReservation.seatId == seat.id || activeReservation.seatNumber == seat.seatNumber))
                                                Box(modifier = Modifier.weight(1f)) {
                                                    DeskNodeComposable(
                                                        seat = seat,
                                                        isUserSeat = isMySeat,
                                                        onClick = { onSeatClick(seat) }
                                                    )
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeskNodeComposable(
    seat: StudySeatDto,
    isUserSeat: Boolean = false,
    onClick: () -> Unit
) {
    val state = seat.currentOccupancyState

    val statusColor = when {
        isUserSeat -> SeatAvailable
        state == "AVAILABLE" -> SeatAvailable
        state == "OCCUPIED" -> SeatOccupied
        state == "RESERVED" -> SeatReserved
        state == "MAINTENANCE" -> SeatMaintenance
        else -> SeatMaintenance
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (isUserSeat) 2.dp else 1.5.dp,
                color = if (isUserSeat) SeatAvailable else statusColor.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = statusColor.copy(alpha = if (isUserSeat) 0.22f else 0.16f)
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.EventSeat,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = seat.seatNumber,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isUserSeat) "YOUR SEAT" else state,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun MyReservationsTab(
    myReservationsState: NetworkResult<List<SeatReservationDto>>,
    onScanQrClick: (reservationId: String, deskNumber: String) -> Unit,
    onCheckOutClick: (reservationId: String) -> Unit,
    onCancelClick: (SeatReservationDto) -> Unit,
    onRetry: () -> Unit
) {
    when (myReservationsState) {
        is NetworkResult.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        is NetworkResult.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = myReservationsState.message, color = AlertError)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onRetry) { Text("Retry") }
                }
            }
        }

        is NetworkResult.Success -> {
            val reservations = myReservationsState.data
            if (reservations.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Study Space Reservations",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Switch to the Interactive Seat Map tab to choose a floor and book a desk.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text(
                            text = "Your Campus Space Bookings (${reservations.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    items(items = reservations, key = { it.id }) { res ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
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
                                            text = "Study Desk ${res.seatNumber}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${res.areaName} • ${res.floorName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .background(
                                                color = if (res.status == "PENDING_CHECKIN") Color(0xFF1976D2).copy(alpha = 0.12f) else AlertSuccess.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = res.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (res.status == "PENDING_CHECKIN") Color(0xFF1976D2) else AlertSuccess,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = formatTimeWindow(res.startTime, res.endTime),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // QR Token Badge
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.QrCode,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "QR Token: ${res.qrToken}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (res.status == "PENDING_CHECKIN") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = { onScanQrClick(res.id, res.seatNumber) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = SageGreen)
                                    ) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Scan Desk QR to Check In")
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { onCancelClick(res) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertError),
                                        border = BorderStroke(1.dp, AlertError)
                                    ) {
                                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Cancel Reservation")
                                    }
                                } else if (res.status == "CHECKED_IN") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = { onCheckOutClick(res.id) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Check Out Early (Release Desk)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
