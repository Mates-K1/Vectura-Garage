package com.fearmikey.garage.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fearmikey.garage.data.local.entity.RecallCampaignState
import kotlinx.coroutines.flow.Flow

@Dao
interface RecallCampaignStateDao {
    @Query("SELECT * FROM recall_campaign_states WHERE vehicleId = :vehicleId")
    fun getStatesForVehicle(vehicleId: Long): Flow<List<RecallCampaignState>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveState(state: RecallCampaignState)

    /** Back to "not checked" (no row). The sync triggers record the delete like any other. */
    @Query("DELETE FROM recall_campaign_states WHERE vehicleId = :vehicleId AND campaignNumber = :campaignNumber")
    suspend fun clearState(vehicleId: Long, campaignNumber: String)
}
