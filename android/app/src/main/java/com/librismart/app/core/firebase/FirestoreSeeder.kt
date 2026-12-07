package com.librismart.app.core.firebase

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/**
 * Seeds initial library categories, books (with physical barcode copies),
 * floors, study areas, and study seats into Cloud Firestore if the database is empty.
 */
object FirestoreSeeder {

    private val mutex = Mutex()
    @Volatile
    private var seeded = false

    suspend fun seedIfNeeded(db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
        if (seeded) return
        mutex.withLock {
            if (seeded) return
            try {
                val existingBooks = db.collection("books").limit(1).get().await()
                if (existingBooks.isEmpty) {
                    seedCategories(db)
                    seedBooks(db)
                }
                val existingFloors = db.collection("floors").limit(1).get().await()
                if (existingFloors.isEmpty) {
                    seedFloorsAndSeats(db)
                }
                seeded = true
            } catch (_: Exception) {
                // Non-fatal: will retry on next call if offline or permission error
            }
        }
    }

    private suspend fun seedCategories(db: FirebaseFirestore) {
        val categories = listOf(
            mapOf("id" to 1, "name" to "Computer Science", "description" to "Algorithms, AI, Databases, and Software Engineering"),
            mapOf("id" to 2, "name" to "Mathematics", "description" to "Calculus, Linear Algebra, Probability, and Discrete Math"),
            mapOf("id" to 3, "name" to "Electronics & IoT", "description" to "Digital Logic, Embedded Systems, and Microcontrollers"),
            mapOf("id" to 4, "name" to "Literature & Humanities", "description" to "Classic Fiction, Philosophy, and Communication"),
            mapOf("id" to 5, "name" to "Competitive Exams", "description" to "GATE, GRE, and Placement Preparation")
        )
        val batch = db.batch()
        for (cat in categories) {
            val docRef = db.collection("categories").document(cat["id"].toString())
            batch.set(docRef, cat)
        }
        batch.commit().await()
    }

    private suspend fun seedBooks(db: FirebaseFirestore) {
        val today = LocalDate.now().toString()
        val books = listOf(
            mapOf(
                "id" to "book-clrs",
                "isbn" to "9780262046305",
                "title" to "Introduction to Algorithms",
                "author" to "Thomas H. Cormen, Charles E. Leiserson",
                "publisher" to "MIT Press",
                "edition" to "4th Edition",
                "publicationYear" to 2022,
                "categoryId" to 1,
                "categoryName" to "Computer Science",
                "language" to "English",
                "description" to "Comprehensive guide to modern algorithms, data structures, graph theory, and dynamic programming.",
                "coverImageUrl" to "https://covers.openlibrary.org/b/isbn/9780262046305-L.jpg",
                "shelfLocation" to "CS-A1",
                "copies" to listOf(
                    mapOf("id" to "copy-clrs-1", "bookId" to "book-clrs", "barcode" to "LIB-1001", "copyNumber" to 1, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today),
                    mapOf("id" to "copy-clrs-2", "bookId" to "book-clrs", "barcode" to "LIB-1002", "copyNumber" to 2, "status" to "AVAILABLE", "conditionNotes" to "New", "acquiredDate" to today)
                )
            ),
            mapOf(
                "id" to "book-clean-code",
                "isbn" to "9780132350884",
                "title" to "Clean Code",
                "author" to "Robert C. Martin",
                "publisher" to "Prentice Hall",
                "edition" to "1st Edition",
                "publicationYear" to 2008,
                "categoryId" to 1,
                "categoryName" to "Computer Science",
                "language" to "English",
                "description" to "A handbook of agile software craftsmanship with practical principles for writing readable, maintainable code.",
                "coverImageUrl" to "https://covers.openlibrary.org/b/isbn/9780132350884-L.jpg",
                "shelfLocation" to "CS-B2",
                "copies" to listOf(
                    mapOf("id" to "copy-cc-1", "bookId" to "book-clean-code", "barcode" to "LIB-1003", "copyNumber" to 1, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today),
                    mapOf("id" to "copy-cc-2", "bookId" to "book-clean-code", "barcode" to "LIB-1004", "copyNumber" to 2, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today)
                )
            ),
            mapOf(
                "id" to "book-os",
                "isbn" to "9781119800361",
                "title" to "Operating System Concepts",
                "author" to "Abraham Silberschatz, Peter B. Galvin",
                "publisher" to "Wiley",
                "edition" to "10th Edition",
                "publicationYear" to 2021,
                "categoryId" to 1,
                "categoryName" to "Computer Science",
                "language" to "English",
                "description" to "Core concepts of process scheduling, memory management, concurrency, and file systems.",
                "coverImageUrl" to "https://covers.openlibrary.org/b/isbn/9781119800361-L.jpg",
                "shelfLocation" to "CS-C4",
                "copies" to listOf(
                    mapOf("id" to "copy-os-1", "bookId" to "book-os", "barcode" to "LIB-1005", "copyNumber" to 1, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today)
                )
            ),
            mapOf(
                "id" to "book-linear-alg",
                "isbn" to "9780980232776",
                "title" to "Introduction to Linear Algebra",
                "author" to "Gilbert Strang",
                "publisher" to "Wellesley-Cambridge Press",
                "edition" to "5th Edition",
                "publicationYear" to 2016,
                "categoryId" to 2,
                "categoryName" to "Mathematics",
                "language" to "English",
                "description" to "Foundational linear algebra covering vector spaces, eigenvalues, SVD, and applications in data science.",
                "coverImageUrl" to "https://covers.openlibrary.org/b/isbn/9780980232776-L.jpg",
                "shelfLocation" to "MATH-A3",
                "copies" to listOf(
                    mapOf("id" to "copy-la-1", "bookId" to "book-linear-alg", "barcode" to "LIB-2001", "copyNumber" to 1, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today),
                    mapOf("id" to "copy-la-2", "bookId" to "book-linear-alg", "barcode" to "LIB-2002", "copyNumber" to 2, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today)
                )
            ),
            mapOf(
                "id" to "book-digital-design",
                "isbn" to "9780134549897",
                "title" to "Digital Design",
                "author" to "M. Morris Mano, Michael D. Ciletti",
                "publisher" to "Pearson",
                "edition" to "6th Edition",
                "publicationYear" to 2018,
                "categoryId" to 3,
                "categoryName" to "Electronics & IoT",
                "language" to "English",
                "description" to "Logic gates, Boolean algebra, combinational and sequential circuits, and HDL design.",
                "coverImageUrl" to "https://covers.openlibrary.org/b/isbn/9780134549897-L.jpg",
                "shelfLocation" to "ECE-A1",
                "copies" to listOf(
                    mapOf("id" to "copy-dd-1", "bookId" to "book-digital-design", "barcode" to "LIB-3001", "copyNumber" to 1, "status" to "AVAILABLE", "conditionNotes" to "New", "acquiredDate" to today)
                )
            ),
            mapOf(
                "id" to "book-1984",
                "isbn" to "9780451524935",
                "title" to "1984",
                "author" to "George Orwell",
                "publisher" to "Signet Classic",
                "edition" to "Reprint",
                "publicationYear" to 1950,
                "categoryId" to 4,
                "categoryName" to "Literature & Humanities",
                "language" to "English",
                "description" to "Dystopian classic exploring surveillance, truth, and individual freedom.",
                "coverImageUrl" to "https://covers.openlibrary.org/b/isbn/9780451524935-L.jpg",
                "shelfLocation" to "LIT-D2",
                "copies" to listOf(
                    mapOf("id" to "copy-1984-1", "bookId" to "book-1984", "barcode" to "LIB-4001", "copyNumber" to 1, "status" to "AVAILABLE", "conditionNotes" to "Good", "acquiredDate" to today)
                )
            )
        )

        val batch = db.batch()
        for (book in books) {
            val docRef = db.collection("books").document(book["id"] as String)
            batch.set(docRef, book)
        }
        batch.commit().await()
    }

    private suspend fun seedFloorsAndSeats(db: FirebaseFirestore) {
        val floors = listOf(
            mapOf(
                "id" to 1,
                "floorNumber" to 1,
                "floorName" to "Ground Floor - Reading Hall",
                "isActive" to true,
                "areas" to listOf(
                    mapOf(
                        "id" to 1,
                        "floorId" to 1,
                        "name" to "Quiet Reading Zone",
                        "noisePolicy" to "SILENT",
                        "hasPowerOutlets" to true,
                        "hasComputers" to false
                    ),
                    mapOf(
                        "id" to 2,
                        "floorId" to 1,
                        "name" to "Collaborative Pods",
                        "noisePolicy" to "MODERATE",
                        "hasPowerOutlets" to true,
                        "hasComputers" to false
                    )
                )
            ),
            mapOf(
                "id" to 2,
                "floorNumber" to 2,
                "floorName" to "First Floor - Digital Lab",
                "isActive" to true,
                "areas" to listOf(
                    mapOf(
                        "id" to 3,
                        "floorId" to 2,
                        "name" to "Computer Workstations",
                        "noisePolicy" to "QUIET",
                        "hasPowerOutlets" to true,
                        "hasComputers" to true
                    )
                )
            )
        )

        val batch = db.batch()
        for (floor in floors) {
            batch.set(db.collection("floors").document(floor["id"].toString()), floor)
        }

        val seats = mutableListOf<Map<String, Any>>()
        // Floor 1, Area 1: 8 seats (A1..A8)
        for (i in 1..8) {
            val row = (i - 1) / 4
            val col = (i - 1) % 4
            seats.add(
                mapOf(
                    "id" to "seat-1-1-$i",
                    "areaId" to 1,
                    "floorId" to 1,
                    "floorNumber" to 1,
                    "seatNumber" to "A$i",
                    "gridX" to col,
                    "gridY" to row,
                    "qrIdentifier" to "LIBRISMART-SEAT-A$i",
                    "seatStatus" to "ACTIVE"
                )
            )
        }
        // Floor 1, Area 2: 4 seats (B1..B4)
        for (i in 1..4) {
            seats.add(
                mapOf(
                    "id" to "seat-1-2-$i",
                    "areaId" to 2,
                    "floorId" to 1,
                    "floorNumber" to 1,
                    "seatNumber" to "B$i",
                    "gridX" to (i - 1),
                    "gridY" to 0,
                    "qrIdentifier" to "LIBRISMART-SEAT-B$i",
                    "seatStatus" to "ACTIVE"
                )
            )
        }
        // Floor 2, Area 3: 6 seats (C1..C6)
        for (i in 1..6) {
            val row = (i - 1) / 3
            val col = (i - 1) % 3
            seats.add(
                mapOf(
                    "id" to "seat-2-3-$i",
                    "areaId" to 3,
                    "floorId" to 2,
                    "floorNumber" to 2,
                    "seatNumber" to "C$i",
                    "gridX" to col,
                    "gridY" to row,
                    "qrIdentifier" to "LIBRISMART-SEAT-C$i",
                    "seatStatus" to "ACTIVE"
                )
            )
        }

        for (seat in seats) {
            batch.set(db.collection("seats").document(seat["id"] as String), seat)
        }
        batch.commit().await()
    }
}
