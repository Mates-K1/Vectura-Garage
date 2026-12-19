package com.fearmikey.garage.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.fearmikey.garage.data.local.GarageDatabase
import com.fearmikey.garage.data.local.dao.CustomDocumentDao
import com.fearmikey.garage.data.local.dao.LubeLoggerPendingDeleteDao
import com.fearmikey.garage.data.local.entity.CustomDocument
import com.fearmikey.garage.data.local.entity.LubeLoggerPendingDelete
import com.fearmikey.garage.data.local.entity.LubeLoggerRecordType
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * User-named vehicle documents (warranty, roadside assistance, title, loan...), synced with
 * LubeLogger tax records (issue #126).
 */
@Singleton
class CustomDocumentRepository @Inject constructor(
    private val dao: CustomDocumentDao,
    private val imageStorageManager: ImageStorageManager,
    private val pendingDeleteDao: LubeLoggerPendingDeleteDao? = null,
    private val database: GarageDatabase? = null,
) {
    fun getDocumentsForVehicle(vehicleId: Long): Flow<List<CustomDocument>> = dao.getForVehicle(vehicleId)

    suspend fun getDocument(id: Long): CustomDocument? = dao.getById(id)

    /**
     * Saves [document], first copying [newPickedFiles] (images or PDFs) into app storage and
     * appending them to its attachments. Files of [removedAttachments] that are no longer attached
     * are deleted. An unreadable pick is skipped.
     */
    suspend fun saveDocument(
        document: CustomDocument,
        newPickedFiles: List<Uri> = emptyList(),
        removedAttachments: List<MaintenanceAttachment> = emptyList(),
    ): Long {
        val added = newPickedFiles.mapNotNull { uri ->
            try {
                MaintenanceAttachment(
                    filename = imageStorageManager.copyPickedFileToInternalStorage(uri),
                    name = imageStorageManager.displayNameOf(uri),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        val finalDocument = if (added.isEmpty()) document else document.copy(attachments = document.attachments + added)
        val id = dao.upsert(finalDocument)
        val kept = finalDocument.attachments.map { it.filename }.toSet()
        removedAttachments.filter { it.filename !in kept }.forEach { imageStorageManager.deleteImage(it.filename) }
        return id
    }

    /** Deletes a document and its files and, if it was synced, queues the LubeLogger tax record delete. */
    suspend fun deleteDocument(document: CustomDocument) {
        val remoteId = document.lubeLoggerId
        if (remoteId != null && pendingDeleteDao != null && database != null) {
            database.withTransaction {
                pendingDeleteDao.insert(
                    LubeLoggerPendingDelete(
                        type = LubeLoggerRecordType.TAX,
                        lubeLoggerId = remoteId,
                        lubeLoggerVehicleId = document.vehicleId,
                    ),
                )
                dao.delete(document)
            }
        } else {
            dao.delete(document)
        }
        document.attachments.forEach { imageStorageManager.deleteImage(it.filename) }
    }

    /** Inserts or replaces a document pulled from (or linked to) LubeLogger. */
    suspend fun saveDocumentFromSync(document: CustomDocument): Long = dao.upsert(document)

    /** Deletes a document already deleted in LubeLogger (and its files), without queuing a server delete. */
    suspend fun deleteDocumentFromSync(document: CustomDocument) {
        dao.delete(document)
        document.attachments.forEach { imageStorageManager.deleteImage(it.filename) }
    }

    fun attachmentFile(filename: String): File = imageStorageManager.imageFile(filename)
}
