package com.librismart.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.firebase.FirestoreSeeder
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.SeatApiService
import com.librismart.app.data.remote.dto.DemoQrDto
import com.librismart.app.data.remote.dto.FloorDto
import com.librismart.app.data.remote.dto.MessageResponseDto
import com.librismart.app.data.remote.dto.OccupancyDto
import com.librismart.app.data.remote.dto.SeatReservationDto
import com.librismart.app.data.remote.dto.StudyAreaDto
import com.librismart.app.data.remote.dto.StudySeatDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

class SeatReservationRepository(
    @Suppress("UNUSED_PARAMETER") seatApiService: SeatApiService? = null
) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getOccupancy(): NetworkResult<OccupancyDto> {
        return withContext(Dispatchers.IO) {
            try {
                FirestoreSeeder.seedIfNeeded(db)
                val seatsSnap = db.collection("seats").get().await()
                val resSnap = db.collection("reservations")
                    .whereIn("status", listOf("PENDING_CHECKIN", "RESERVED", "CHECKED_IN"))
                    .get()
                    .await()

                val resBySeat = resSnap.documents.associateBy { it.getString("seatId") ?: "" }
                var occupied = 0
                var reserved = 0
                var maintenance = 0
                var available = 0

                for (seat in seatsSnap.documents) {
                    val seatId = seat.getString("id") ?: seat.id
                    val seatStatus = seat.getString("seatStatus") ?: "ACTIVE"
                    if (seatStatus == "MAINTENANCE") {
                        maintenance++
                    } else {
                        val activeRes = resBySeat[seatId]
                        when (activeRes?.getString("status")) {
                            "CHECKED_IN" -> occupied++
                            "PENDING_CHECKIN", "RESERVED" -> reserved++
                            else -> available++
                        }
                    }
                }

                val total = seatsSnap.size()
                val pct = if (total > 0) ((occupied + reserved) * 100.0) / total else 0.0
                NetworkResult.Success(
                    OccupancyDto(
                        totalSpots = total,
                        occupiedSpots = occupied,
                        reservedSpots = reserved,
                        availableSpots = available,
                        maintenanceSpots = maintenance,
                        occupancyPercentage = pct,
                        updatedAt = Instant.now().toString()
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load library occupancy: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getFloors(): NetworkResult<List<FloorDto>> {
        return withContext(Dispatchers.IO) {
            try {
                FirestoreSeeder.seedIfNeeded(db)
                val floorsSnap = db.collection("floors").get().await()
                val seatsSnap = db.collection("seats").get().await()
                val resSnap = db.collection("reservations")
                    .whereIn("status", listOf("PENDING_CHECKIN", "RESERVED", "CHECKED_IN"))
                    .get()
                    .await()
                val busySeatIds = resSnap.documents.mapNotNull { it.getString("seatId") }.toSet()

                val floors = floorsSnap.documents.mapNotNull { doc ->
                    val floorId = doc.getLong("id")?.toInt() ?: return@mapNotNull null
                    @Suppress("UNCHECKED_CAST")
                    val rawAreas = doc.get("areas") as? List<Map<String, Any?>> ?: emptyList()
                    val areas = rawAreas.map { a ->
                        val areaId = (a["id"] as? Long)?.toInt() ?: 0
                        val areaSeats = seatsSnap.documents.filter {
                            (it.getLong("areaId")?.toInt() == areaId)
                        }
                        val availCount = areaSeats.count { s ->
                            val sid = s.getString("id") ?: s.id
                            (s.getString("seatStatus") ?: "ACTIVE") == "ACTIVE" && sid !in busySeatIds
                        }
                        StudyAreaDto(
                            id = areaId,
                            floorId = floorId,
                            name = a["name"] as? String ?: "Study Area",
                            noisePolicy = a["noisePolicy"] as? String ?: "QUIET",
                            hasPowerOutlets = a["hasPowerOutlets"] as? Boolean ?: true,
                            hasComputers = a["hasComputers"] as? Boolean ?: false,
                            totalSeatsCount = areaSeats.size,
                            availableSeatsCount = availCount
                        )
                    }
                    FloorDto(
                        id = floorId,
                        floorNumber = (doc.getLong("floorNumber") ?: 1L).toInt(),
                        floorName = doc.getString("floorName") ?: "Floor $floorId",
                        isActive = doc.getBoolean("isActive") ?: true,
                        areas = areas
                    )
                }.sortedBy { it.floorNumber }

                NetworkResult.Success(floors)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load library floors: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getSeatMap(
        floorId: Int? = null,
        areaId: Int? = null,
        @Suppress("UNUSED_PARAMETER") startTime: String? = null,
        @Suppress("UNUSED_PARAMETER") endTime: String? = null
    ): NetworkResult<List<StudySeatDto>> {
        return withContext(Dispatchers.IO) {
            try {
                FirestoreSeeder.seedIfNeeded(db)
                val seatsSnap = db.collection("seats").get().await()
                val resSnap = db.collection("reservations")
                    .whereIn("status", listOf("PENDING_CHECKIN", "RESERVED", "CHECKED_IN"))
                    .get()
                    .await()
                val resBySeat = resSnap.documents.associateBy { it.getString("seatId") ?: "" }

                val seats = seatsSnap.documents.mapNotNull { doc ->
                    val sFloorId = (doc.getLong("floorId") ?: 1L).toInt()
                    val sAreaId = (doc.getLong("areaId") ?: 1L).toInt()
                    if (floorId != null && sFloorId != floorId) return@mapNotNull null
                    if (areaId != null && sAreaId != areaId) return@mapNotNull null

                    val sid = doc.getString("id") ?: doc.id
                    val seatStatus = doc.getString("seatStatus") ?: "ACTIVE"
                    val activeRes = resBySeat[sid]
                    val occupancyState = when {
                        seatStatus == "MAINTENANCE" -> "MAINTENANCE"
                        activeRes?.getString("status") == "CHECKED_IN" -> "OCCUPIED"
                        activeRes?.getString("status") in listOf("PENDING_CHECKIN", "RESERVED") -> "RESERVED"
                        else -> "AVAILABLE"
                    }

                    StudySeatDto(
                        id = sid,
                        areaId = sAreaId,
                        floorId = sFloorId,
                        floorNumber = (doc.getLong("floorNumber") ?: 1L).toInt(),
                        seatNumber = doc.getString("seatNumber") ?: "",
                        gridX = (doc.getLong("gridX") ?: 0L).toInt(),
                        gridY = (doc.getLong("gridY") ?: 0L).toInt(),
                        qrIdentifier = doc.getString("qrIdentifier") ?: "LIBRISMART-SEAT-$sid",
                        seatStatus = seatStatus,
                        currentOccupancyState = occupancyState,
                        activeReservationId = activeRes?.getString("id") ?: activeRes?.id,
                        reservationStartTime = activeRes?.getString("startTime"),
                        reservationEndTime = activeRes?.getString("endTime")
                    )
                }.sortedBy { it.seatNumber }

                NetworkResult.Success(seats)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load seat layout map: ${e.localizedMessage}")
            }
        }
    }

    suspend fun reserveSeat(
        seatId: String,
        startTimeIso: String,
        endTimeIso: String
    ): NetworkResult<SeatReservationDto> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val seatDoc = db.collection("seats").document(seatId).get().await()
                if (!seatDoc.exists()) {
                    return@withContext NetworkResult.Error("Seat not found", 404)
                }

                // Check if seat already has active reservation
                val existingRes = db.collection("reservations")
                    .whereEqualTo("seatId", seatId)
                    .whereIn("status", listOf("PENDING_CHECKIN", "RESERVED", "CHECKED_IN"))
                    .get()
                    .await()
                if (!existingRes.isEmpty) {
                    return@withContext NetworkResult.Error("This seat is already reserved or occupied.")
                }

                val userDoc = db.collection("users").document(uid).get().await()
                val studentName = userDoc.getString("fullName") ?: "Student"
                val floorId = (seatDoc.getLong("floorId") ?: 1L).toInt()
                val areaId = (seatDoc.getLong("areaId") ?: 1L).toInt()
                val floorDoc = db.collection("floors").document(floorId.toString()).get().await()
                val floorName = floorDoc.getString("floorName") ?: "Floor $floorId"
                @Suppress("UNCHECKED_CAST")
                val areaName = ((floorDoc.get("areas") as? List<Map<String, Any?>>)
                    ?.firstOrNull { (it["id"] as? Long)?.toInt() == areaId }
                    ?.get("name") as? String) ?: "Study Area"

                val resId = UUID.randomUUID().toString()
                val seatNumber = seatDoc.getString("seatNumber") ?: ""
                val qrToken = seatDoc.getString("qrIdentifier") ?: "LIBRISMART-SEAT-$seatNumber"

                val resMap = hashMapOf<String, Any?>(
                    "id" to resId,
                    "seatId" to seatId,
                    "seatNumber" to seatNumber,
                    "areaName" to areaName,
                    "floorName" to floorName,
                    "studentUserId" to uid,
                    "studentName" to studentName,
                    "startTime" to startTimeIso,
                    "endTime" to endTimeIso,
                    "status" to "PENDING_CHECKIN",
                    "checkInTime" to null,
                    "checkOutTime" to null,
                    "qrToken" to qrToken
                )
                db.collection("reservations").document(resId).set(resMap).await()

                val created = db.collection("reservations").document(resId).get().await().toReservationDto()
                    ?: return@withContext NetworkResult.Error("Failed to read reservation")
                NetworkResult.Success(created)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to reserve study desk: ${e.localizedMessage}")
            }
        }
    }

    suspend fun cancelReservation(reservationId: String): NetworkResult<MessageResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                db.collection("reservations").document(reservationId)
                    .update("status", "CANCELLED")
                    .await()
                NetworkResult.Success(MessageResponseDto("Reservation cancelled."))
            } catch (e: Exception) {
                NetworkResult.Error("Failed to cancel reservation: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getMyReservations(): NetworkResult<List<SeatReservationDto>> {
        return withContext(Dispatchers.IO) {
            try {
                val uid = auth.currentUser?.uid
                    ?: return@withContext NetworkResult.Error("Not signed in", 401)
                val snap = db.collection("reservations")
                    .whereEqualTo("studentUserId", uid)
                    .get()
                    .await()
                val items = snap.documents.mapNotNull { it.toReservationDto() }
                    .sortedByDescending { it.startTime }
                NetworkResult.Success(items)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load reservations: ${e.localizedMessage}")
            }
        }
    }

    suspend fun checkIn(reservationId: String, qrIdentifier: String): NetworkResult<SeatReservationDto> {
        return withContext(Dispatchers.IO) {
            try {
                val docRef = db.collection("reservations").document(reservationId)
                val doc = docRef.get().await()
                if (!doc.exists()) {
                    return@withContext NetworkResult.Error("Reservation not found", 404)
                }
                val expectedQr = doc.getString("qrToken") ?: ""
                val scanned = qrIdentifier.trim()
                if (expectedQr.isNotBlank() && scanned != expectedQr && !scanned.contains(expectedQr)) {
                    return@withContext NetworkResult.Error("QR code does not match reserved desk.")
                }

                docRef.update(
                    mapOf(
                        "status" to "CHECKED_IN",
                        "checkInTime" to Instant.now().toString()
                    )
                ).await()

                val updated = docRef.get().await().toReservationDto()
                    ?: return@withContext NetworkResult.Error("Failed to load updated reservation")
                NetworkResult.Success(updated)
            } catch (e: Exception) {
                NetworkResult.Error("QR Check-in failed: ${e.localizedMessage}")
            }
        }
    }

    suspend fun checkOut(reservationId: String): NetworkResult<SeatReservationDto> {
        return withContext(Dispatchers.IO) {
            try {
                val docRef = db.collection("reservations").document(reservationId)
                docRef.update(
                    mapOf(
                        "status" to "CHECKED_OUT",
                        "checkOutTime" to Instant.now().toString()
                    )
                ).await()
                val updated = docRef.get().await().toReservationDto()
                    ?: return@withContext NetworkResult.Error("Failed to load updated reservation")
                NetworkResult.Success(updated)
            } catch (e: Exception) {
                NetworkResult.Error("Desk check-out failed: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getDemoQr(seatId: String): NetworkResult<DemoQrDto> {
        return withContext(Dispatchers.IO) {
            try {
                val seatDoc = db.collection("seats").document(seatId).get().await()
                val seatNumber = seatDoc.getString("seatNumber") ?: seatId
                val qr = seatDoc.getString("qrIdentifier") ?: "LIBRISMART-SEAT-$seatNumber"
                NetworkResult.Success(
                    DemoQrDto(
                        seatId = seatId,
                        seatNumber = seatNumber,
                        areaName = "Study Zone",
                        floorName = "Floor ${seatDoc.getLong("floorNumber") ?: 1}",
                        qrIdentifier = qr,
                        instructions = "Use this QR code to simulate scanning the desk sticker."
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch demo QR: ${e.localizedMessage}")
            }
        }
    }

    private fun DocumentSnapshot.toReservationDto(): SeatReservationDto? {
        if (!exists()) return null
        return SeatReservationDto(
            id = getString("id") ?: id,
            seatId = getString("seatId") ?: "",
            seatNumber = getString("seatNumber") ?: "",
            areaName = getString("areaName") ?: "",
            floorName = getString("floorName") ?: "",
            studentUserId = getString("studentUserId") ?: "",
            studentName = getString("studentName"),
            startTime = getString("startTime") ?: "",
            endTime = getString("endTime") ?: "",
            status = (getString("status") ?: "PENDING_CHECKIN").let {
                if (it == "RESERVED") "PENDING_CHECKIN" else it
            },
            checkInTime = getString("checkInTime"),
            checkOutTime = getString("checkOutTime"),
            qrToken = getString("qrToken") ?: ""
        )
    }
}
