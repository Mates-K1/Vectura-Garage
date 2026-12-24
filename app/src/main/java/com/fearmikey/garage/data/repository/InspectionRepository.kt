package com.fearmikey.garage.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.fearmikey.garage.data.inspection.InspectionDone
import com.fearmikey.garage.data.inspection.InspectionDraft
import com.fearmikey.garage.data.local.GarageDatabase
import com.fearmikey.garage.data.local.dao.MaintenanceDao
import com.fearmikey.garage.data.local.dao.VehicleRegistrationDao
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Inspection done" (Garage Server issue #53): writes the inspection's timeline record and, for a passed
 * inspection, the registration's new inspection date, expiration and result in one Room transaction, so
 * the sync outbox and LubeLogger never see one without the other.
 */
@Singleton
class InspectionRepository @Inject constructor(
    private val database: GarageDatabase,
    private val maintenanceDao: MaintenanceDao,
    private val registrationDao: VehicleRegistrationDao,
    private val imageStorageManager: ImageStorageManager,
) {
    /** Saves [draft] for [vehicleId]; [certificates] (PDFs or photos from the picker) are copied into app storage first. */
    suspend fun save(vehicleId: Long, draft: InspectionDraft, certificates: List<Uri>): Long {
        val attachments = certificates.mapNotNull { uri ->
            try {
                MaintenanceAttachment(
                    filename = imageStorageManager.copyPickedFileToInternalStorage(uri),
                    name = imageStorageManager.displayNameOf(uri),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // Unreadable pick (revoked grant): skip just that file.
            }
        }
        return try {
            database.withTransaction {
                val id = maintenanceDao.upsert(InspectionDone.record(vehicleId, draft).copy(attachments = attachments))
                InspectionDone.updatedRegistration(registrationDao.getByVehicleId(vehicleId).first(), vehicleId, draft)
                    ?.let { registrationDao.upsert(it) }
                id
            }
        } catch (e: Exception) {
            // Nothing was saved: don't leave the copied files behind.
            attachments.forEach { imageStorageManager.deleteImage(it.filename) }
            throw e
        }
    }
}
