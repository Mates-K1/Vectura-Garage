package com.fearmikey.garage.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.trip.TripUnits
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trip_records WHERE vehicleId = :vehicleId ORDER BY startDate DESC")
    fun getTripsForVehicle(vehicleId: Long): Flow<List<TripRecord>>

    /** Every vehicle's trips, for the mileage report's "All vehicles" choice. */
    @Query("SELECT * FROM trip_records ORDER BY startDate DESC")
    fun getAllTrips(): Flow<List<TripRecord>>

    /** The vehicle's most recent trip (by start), for the default category of the next one. */
    @Query("SELECT * FROM trip_records WHERE vehicleId = :vehicleId ORDER BY startDate DESC LIMIT 1")
    suspend fun getLatestTripForVehicle(vehicleId: Long): TripRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripRecord): Long

    @Update
    suspend fun updateTrip(trip: TripRecord)

    @Delete
    suspend fun deleteTrip(trip: TripRecord)

    /**
     * Older rows whose distance is still in the unit it was typed in (odometer span != distance;
     * same rule and tolerance as TripUnits.isCanonical, docs/DECISIONS.md D7).
     */
    @Query("SELECT * FROM trip_records WHERE " + TripUnits.NOT_CANONICAL_SQL)
    suspend fun getTripsWithoutCanonicalDistance(): List<TripRecord>

    @Update
    suspend fun updateTrips(trips: List<TripRecord>)
}
