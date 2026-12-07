package com.librismart.app.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.librismart.app.core.firebase.FirestoreSeeder
import com.librismart.app.core.network.NetworkResult
import com.librismart.app.data.remote.api.BookApiService
import com.librismart.app.data.remote.dto.BookCopyDto
import com.librismart.app.data.remote.dto.BookCreateRequestDto
import com.librismart.app.data.remote.dto.BookDto
import com.librismart.app.data.remote.dto.BookListResponseDto
import com.librismart.app.data.remote.dto.CategoryDto
import com.librismart.app.data.remote.dto.MessageResponseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

class BookRepository(
    @Suppress("UNUSED_PARAMETER") bookApiService: BookApiService? = null
) {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getBooks(
        query: String? = null,
        categoryId: Int? = null,
        availableOnly: Boolean = false,
        page: Int = 1,
        size: Int = 30
    ): NetworkResult<BookListResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                FirestoreSeeder.seedIfNeeded(db)
                val snapshot = db.collection("books").get().await()
                val q = query?.trim()?.lowercase().orEmpty()

                val allBooks = snapshot.documents.mapNotNull { it.toBookDto() }
                    .filter { book ->
                        val matchesQuery = q.isEmpty() ||
                            book.title.lowercase().contains(q) ||
                            book.author.lowercase().contains(q) ||
                            book.isbn.lowercase().contains(q)
                        val matchesCat = categoryId == null || book.categoryId == categoryId
                        val matchesAvail = !availableOnly || book.availableCopiesCount > 0
                        matchesQuery && matchesCat && matchesAvail
                    }
                    .sortedBy { it.title.lowercase() }

                val total = allBooks.size
                val fromIndex = ((page - 1).coerceAtLeast(0) * size).coerceAtMost(total)
                val toIndex = (fromIndex + size).coerceAtMost(total)
                val paged = allBooks.subList(fromIndex, toIndex)

                NetworkResult.Success(
                    BookListResponseDto(
                        items = paged,
                        total = total,
                        page = page,
                        size = size
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch book catalogue: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getCategories(): NetworkResult<List<CategoryDto>> {
        return withContext(Dispatchers.IO) {
            try {
                FirestoreSeeder.seedIfNeeded(db)
                val catSnap = db.collection("categories").get().await()
                val bookSnap = db.collection("books").get().await()
                val booksByCat = bookSnap.documents
                    .mapNotNull { it.getLong("categoryId")?.toInt() }
                    .groupingBy { it }
                    .eachCount()

                val categories = catSnap.documents.mapNotNull { doc ->
                    val id = doc.getLong("id")?.toInt() ?: return@mapNotNull null
                    CategoryDto(
                        id = id,
                        name = doc.getString("name") ?: "General",
                        description = doc.getString("description"),
                        bookCount = booksByCat[id] ?: 0
                    )
                }.sortedBy { it.id }

                NetworkResult.Success(categories)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to fetch categories: ${e.localizedMessage}")
            }
        }
    }

    suspend fun getBookDetails(bookId: String): NetworkResult<BookDto> {
        return withContext(Dispatchers.IO) {
            try {
                val doc = db.collection("books").document(bookId).get().await()
                val book = doc.toBookDto()
                    ?: return@withContext NetworkResult.Error("Book not found", 404)
                NetworkResult.Success(book)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to load book details: ${e.localizedMessage}")
            }
        }
    }

    suspend fun createBook(request: BookCreateRequestDto): NetworkResult<BookDto> {
        return withContext(Dispatchers.IO) {
            try {
                val bookId = UUID.randomUUID().toString()
                val today = LocalDate.now().toString()
                val categoryName = if (request.categoryId != null) {
                    db.collection("categories").document(request.categoryId.toString()).get().await()
                        .getString("name") ?: "General"
                } else {
                    "General"
                }

                val copiesCount = request.initialCopiesCount.coerceAtLeast(1)
                val copiesList = (1..copiesCount).map { num ->
                    val copyId = UUID.randomUUID().toString()
                    val barcode = "LIB-${(1000..9999).random()}"
                    mapOf(
                        "id" to copyId,
                        "bookId" to bookId,
                        "barcode" to barcode,
                        "copyNumber" to num,
                        "status" to "AVAILABLE",
                        "conditionNotes" to "New",
                        "acquiredDate" to today
                    )
                }

                val bookMap = hashMapOf<String, Any?>(
                    "id" to bookId,
                    "isbn" to request.isbn.trim(),
                    "title" to request.title.trim(),
                    "author" to request.author.trim(),
                    "publisher" to request.publisher?.trim(),
                    "edition" to request.edition?.trim(),
                    "publicationYear" to request.publicationYear,
                    "categoryId" to request.categoryId,
                    "categoryName" to categoryName,
                    "language" to request.language,
                    "description" to request.description?.trim(),
                    "coverImageUrl" to request.coverImageUrl?.trim(),
                    "shelfLocation" to request.shelfLocation?.trim(),
                    "copies" to copiesList
                )
                db.collection("books").document(bookId).set(bookMap).await()
                val created = db.collection("books").document(bookId).get().await().toBookDto()
                    ?: return@withContext NetworkResult.Error("Failed to read created book")
                NetworkResult.Success(created)
            } catch (e: Exception) {
                NetworkResult.Error("Failed to add book: ${e.localizedMessage}")
            }
        }
    }

    suspend fun addCopy(bookId: String, barcode: String? = null, condition: String? = null): NetworkResult<BookCopyDto> {
        return withContext(Dispatchers.IO) {
            try {
                val docRef = db.collection("books").document(bookId)
                val doc = docRef.get().await()
                if (!doc.exists()) {
                    return@withContext NetworkResult.Error("Book not found", 404)
                }
                @Suppress("UNCHECKED_CAST")
                val existing = (doc.get("copies") as? List<Map<String, Any?>>)?.toMutableList() ?: mutableListOf()
                val nextNum = (existing.maxOfOrNull { (it["copyNumber"] as? Long)?.toInt() ?: 0 } ?: 0) + 1
                val copyId = UUID.randomUUID().toString()
                val resolvedBarcode = barcode?.trim()?.ifBlank { null } ?: "LIB-${(1000..9999).random()}"
                val today = LocalDate.now().toString()

                val newCopyMap = mapOf(
                    "id" to copyId,
                    "bookId" to bookId,
                    "barcode" to resolvedBarcode,
                    "copyNumber" to nextNum,
                    "status" to "AVAILABLE",
                    "conditionNotes" to (condition?.trim()?.ifBlank { null } ?: "Good"),
                    "acquiredDate" to today
                )
                existing.add(newCopyMap)
                docRef.update("copies", existing).await()

                NetworkResult.Success(
                    BookCopyDto(
                        id = copyId,
                        bookId = bookId,
                        barcode = resolvedBarcode,
                        copyNumber = nextNum,
                        status = "AVAILABLE",
                        conditionNotes = newCopyMap["conditionNotes"] as? String,
                        acquiredDate = today
                    )
                )
            } catch (e: Exception) {
                NetworkResult.Error("Failed to add copy: ${e.localizedMessage}")
            }
        }
    }

    suspend fun deleteBook(bookId: String): NetworkResult<MessageResponseDto> {
        return withContext(Dispatchers.IO) {
            try {
                db.collection("books").document(bookId).delete().await()
                NetworkResult.Success(MessageResponseDto("Book deleted successfully."))
            } catch (e: Exception) {
                NetworkResult.Error("Failed to delete book: ${e.localizedMessage}")
            }
        }
    }

    private fun DocumentSnapshot.toBookDto(): BookDto? {
        if (!exists()) return null
        val bookId = getString("id") ?: id
        @Suppress("UNCHECKED_CAST")
        val rawCopies = get("copies") as? List<Map<String, Any?>> ?: emptyList()
        val copies = rawCopies.map { c ->
            BookCopyDto(
                id = c["id"] as? String ?: "",
                bookId = c["bookId"] as? String ?: bookId,
                barcode = c["barcode"] as? String ?: "",
                copyNumber = (c["copyNumber"] as? Long)?.toInt() ?: 1,
                status = c["status"] as? String ?: "AVAILABLE",
                conditionNotes = c["conditionNotes"] as? String,
                acquiredDate = c["acquiredDate"] as? String
            )
        }
        val availableCount = copies.count { it.status == "AVAILABLE" }
        return BookDto(
            id = bookId,
            isbn = getString("isbn") ?: "",
            title = getString("title") ?: "",
            author = getString("author") ?: "",
            publisher = getString("publisher"),
            edition = getString("edition"),
            publicationYear = getLong("publicationYear")?.toInt(),
            categoryId = getLong("categoryId")?.toInt(),
            categoryName = getString("categoryName"),
            language = getString("language") ?: "English",
            description = getString("description"),
            coverImageUrl = getString("coverImageUrl"),
            shelfLocation = getString("shelfLocation"),
            totalCopiesCount = copies.size,
            availableCopiesCount = availableCount,
            copies = copies
        )
    }
}
