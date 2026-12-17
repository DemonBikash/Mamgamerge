package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.MangaDocumentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MangaDao {
    @Query("SELECT * FROM manga_documents ORDER BY lastOpenedAt DESC, createdAt DESC")
    fun observeAllDocuments(): Flow<List<MangaDocumentEntity>>

    @Query("SELECT * FROM manga_documents WHERE id = :id")
    fun observeDocumentById(id: Long): Flow<MangaDocumentEntity?>

    @Query("SELECT * FROM manga_documents WHERE id = :id")
    suspend fun getDocumentById(id: Long): MangaDocumentEntity?

    @Query("SELECT * FROM manga_documents WHERE contentUri = :uri LIMIT 1")
    suspend fun findByContentUri(uri: String): MangaDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(document: MangaDocumentEntity): Long

    @Update
    suspend fun update(document: MangaDocumentEntity)

    @Query(
        "UPDATE manga_documents SET lastReadPage = :lastReadPage, " +
            "hasStartedReading = :hasStartedReading, lastOpenedAt = :lastOpenedAt WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        lastReadPage: Int,
        hasStartedReading: Boolean,
        lastOpenedAt: Long
    )

    @Query("UPDATE manga_documents SET readingMode = :readingMode WHERE id = :id")
    suspend fun updateReadingMode(id: Long, readingMode: String)

    @Query("UPDATE manga_documents SET bookmarksJson = :bookmarksJson WHERE id = :id")
    suspend fun updateBookmarks(id: Long, bookmarksJson: String)

    @Query("UPDATE manga_documents SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("DELETE FROM manga_documents WHERE id = :id")
    suspend fun deleteById(id: Long)
}
