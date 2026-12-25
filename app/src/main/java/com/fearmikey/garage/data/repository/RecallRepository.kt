package com.fearmikey.garage.data.repository

import androidx.annotation.StringRes
import com.fearmikey.garage.R
import com.fearmikey.garage.data.remote.RecallApi
import com.fearmikey.garage.data.remote.dto.RecallDto
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A single open NHTSA safety recall applicable to a vehicle's year/make/model.
 *
 * NHTSA has no VIN-keyed recalls lookup, so a match here isn't verified
 * against the vehicle's specific VIN or trim -- just its year, make and model.
 */
data class VehicleRecall(
    val campaignNumber: String,
    val component: String,
    val summary: String,
    val consequence: String,
    val remedy: String,
    val reportedDate: String?,
    /** True if NHTSA advises not driving the vehicle until repaired. */
    val parkIt: Boolean,
    /** True if NHTSA advises parking outside (e.g. fire risk) until repaired. */
    val parkOutside: Boolean,
)

sealed interface RecallLookupResult {
    data class Success(val recalls: List<VehicleRecall>) : RecallLookupResult
    /** [message] is English (logs, tests); the UI shows [messageRes] (formatted with [messageArg]) when set. */
    data class Error(
        val message: String,
        @StringRes val messageRes: Int? = null,
        val messageArg: Any? = null,
    ) : RecallLookupResult
}

/**
 * Which NHTSA rows belong to the vehicle that was asked about.
 *
 * A multi-model campaign's summary names every model it covers (20V001000's starts "certain
 * 2009-2013 Forester, 2003-2006 Baja, 2004-2011 Impreza, 2004-2014 WRX ..."), so a 2006 WRX
 * listing that opens with "Forester" is still a WRX row. What doesn't belong:
 * * rows NHTSA lists for another year, make or model (compared on letters and digits only, so
 *   "F-150" equals "F150"); a row without those fields is kept;
 * * equipment, tire and child-seat campaigns (`06E060000`, `..T..`, `..C..`: the third character
 *   of NHTSA's campaign number). They cover aftermarket parts sold for the model (replacement
 *   lamps, tires), not the vehicle as built, so they aren't vehicle recalls.
 */
object RecallMatching {
    private fun norm(s: String?): String = s.orEmpty().filter { it.isLetterOrDigit() }.lowercase()

    /** NHTSA campaign numbers look like `20V001000`: year, type letter, sequence. */
    fun isVehicleCampaign(campaignNumber: String?): Boolean {
        val type = campaignNumber?.trim()?.getOrNull(2)?.uppercaseChar() ?: return true
        return type !in NON_VEHICLE_TYPES
    }

    fun forVehicle(rows: List<RecallDto>, year: Int, make: String, model: String): List<RecallDto> =
        rows.filter { row ->
            isVehicleCampaign(row.campaignNumber) &&
                (row.modelYear.isNullOrBlank() || (row.modelYear.trim() == year.toString())) &&
                (row.make.isNullOrBlank() || (norm(row.make) == norm(make))) &&
                (row.model.isNullOrBlank() || (norm(row.model) == norm(model)))
        }

    private val NON_VEHICLE_TYPES = setOf('E', 'T', 'C')
}

/** Looks up open NHTSA safety recalls for a vehicle's year/make/model. */
@Singleton
class RecallRepository @Inject constructor(
    private val recallApi: RecallApi,
) {
    suspend fun getRecalls(year: Int, make: String, model: String): RecallLookupResult {
        return try {
            val response = recallApi.getRecalls(make = make, model = model, modelYear = year)
            RecallLookupResult.Success(
                RecallMatching.forVehicle(response.results, year, make, model).mapNotNull { it.toVehicleRecallOrNull() },
            )
        } catch (e: HttpException) {
            if (e.code() == HTTP_BAD_REQUEST) {
                // NHTSA answers "no campaigns for this year/make/model" with HTTP 400 and a normal
                // `{"Count":0,"results":[]}` body (also for makes/models it doesn't know, e.g.
                // non-US motorcycles), so a 400 here means "no recalls", not a failure.
                RecallLookupResult.Success(emptyList())
            } else {
                RecallLookupResult.Error(
                    "NHTSA's recall service (api.nhtsa.gov) returned an error (HTTP ${e.code()}). Please try again later.",
                    R.string.recall_error_http,
                    e.code(),
                )
            }
        } catch (e: IOException) {
            RecallLookupResult.Error(
                "Couldn't reach NHTSA's recall service (api.nhtsa.gov). Check your internet connection.",
                R.string.recall_error_network,
            )
        } catch (e: Exception) {
            RecallLookupResult.Error(e.message ?: "Unexpected error while checking for recalls.", R.string.recall_error_unexpected)
        }
    }

    /** Entries with no campaign number aren't actionable/displayable, so they're dropped. */
    private fun RecallDto.toVehicleRecallOrNull(): VehicleRecall? {
        val number = campaignNumber?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return VehicleRecall(
            campaignNumber = number,
            component = component?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown component",
            summary = summary.orEmpty(),
            consequence = consequence.orEmpty(),
            remedy = remedy.orEmpty(),
            reportedDate = reportReceivedDate?.trim()?.takeIf { it.isNotBlank() },
            parkIt = parkIt,
            parkOutside = parkOutside,
        )
    }

    private companion object {
        const val HTTP_BAD_REQUEST = 400
    }
}
