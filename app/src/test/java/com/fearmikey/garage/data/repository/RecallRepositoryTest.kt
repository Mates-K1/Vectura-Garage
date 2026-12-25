package com.fearmikey.garage.data.repository

import com.fearmikey.garage.data.remote.RecallApi
import com.fearmikey.garage.data.remote.dto.RecallDto
import com.fearmikey.garage.data.remote.dto.RecallResponse
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class RecallRepositoryTest {

    private fun repoThatThrows(e: Exception) = RecallRepository(
        object : RecallApi {
            override suspend fun getRecalls(make: String, model: String, modelYear: Int): RecallResponse = throw e
        },
    )

    private fun httpError(code: Int) = HttpException(
        Response.error<RecallResponse>(code, """{"Count":0,"Message":"Results returned successfully","results":[]}""".toResponseBody()),
    )

    @Test
    fun `successful response maps recalls`() = runBlocking {
        val repo = RecallRepository(
            object : RecallApi {
                override suspend fun getRecalls(make: String, model: String, modelYear: Int) =
                    RecallResponse(count = 1, results = listOf(RecallDto(campaignNumber = "20V314000")))
            },
        )
        val result = repo.getRecalls(2018, "Honda", "Accord") as RecallLookupResult.Success
        assertEquals(listOf("20V314000"), result.recalls.map { it.campaignNumber })
    }

    @Test
    fun `HTTP 400 is NHTSA's no-results answer and maps to an empty success`() = runBlocking {
        val result = repoThatThrows(httpError(400)).getRecalls(2021, "KTM", "890 Duke")
        assertEquals(RecallLookupResult.Success(emptyList()), result)
    }

    @Test
    fun `other HTTP errors are reported with a readable message`() = runBlocking {
        val result = repoThatThrows(httpError(503)).getRecalls(2021, "KTM", "890 Duke")
        assertTrue(result is RecallLookupResult.Error)
        assertTrue((result as RecallLookupResult.Error).message.contains("HTTP 503"))
    }

    @Test
    fun `network failures are reported as connectivity errors`() = runBlocking {
        val result = repoThatThrows(IOException("timeout")).getRecalls(2021, "KTM", "890 Duke")
        assertTrue((result as RecallLookupResult.Error).message.contains("internet connection"))
    }

    /** What NHTSA returns for make=SUBARU&model=WRX&modelYear=2006 (Dec 2026), plus rows it must never list. */
    private val wrx2006Rows = listOf(
        // Multi-model Takata campaign: its summary starts with "2009-2013 Forester", but it covers 2004-2014 WRX.
        RecallDto(make = "SUBARU", model = "WRX", modelYear = "2006", campaignNumber = "20V001000",
            summary = "Subaru of America, Inc. (Subaru) is recalling certain 2009-2013 Forester, 2003-2006 Baja, 2004-2011 Impreza, 2004-2014 WRX (STI included) ..."),
        // Equipment campaign: aftermarket replacement lamps sold for the model, not the car as built.
        RecallDto(make = "SUBARU", model = "WRX", modelYear = "2006", campaignNumber = "06E060000",
            summary = "CERTAIN AAI MOTORSPORTS COMBINATION LAMPS SOLD AS REPLACEMENT LAMPS ..."),
        // Rows for another model or year must not show up on this vehicle.
        RecallDto(make = "SUBARU", model = "FORESTER", modelYear = "2010", campaignNumber = "20V002000"),
        RecallDto(make = "SUBARU", model = "WRX", modelYear = "2012", campaignNumber = "20V003000"),
    )

    @Test
    fun `only vehicle campaigns listed for the vehicle's own year make and model are kept`() = runBlocking {
        val repo = RecallRepository(
            object : RecallApi {
                override suspend fun getRecalls(make: String, model: String, modelYear: Int) =
                    RecallResponse(count = wrx2006Rows.size, results = wrx2006Rows)
            },
        )
        val result = repo.getRecalls(2006, "Subaru", "WRX") as RecallLookupResult.Success
        assertEquals(listOf("20V001000"), result.recalls.map { it.campaignNumber })
    }

    @Test
    fun `model names match on letters and digits only and rows without them are kept`() {
        val rows = listOf(
            RecallDto(make = "FORD", model = "F-150", modelYear = "2015", campaignNumber = "15V001000"),
            RecallDto(campaignNumber = "15V002000"),
        )
        assertEquals(
            listOf("15V001000", "15V002000"),
            RecallMatching.forVehicle(rows, 2015, "Ford", "f150").map { it.campaignNumber },
        )
    }

    @Test
    fun `equipment tire and child seat campaigns are not vehicle recalls`() {
        assertTrue(RecallMatching.isVehicleCampaign("20V001000"))
        assertTrue(!RecallMatching.isVehicleCampaign("06E060000"))
        assertTrue(!RecallMatching.isVehicleCampaign("19T012000"))
        assertTrue(!RecallMatching.isVehicleCampaign("18C005000"))
        assertTrue(RecallMatching.isVehicleCampaign(null))
    }
}
