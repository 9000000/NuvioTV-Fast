package com.nuvio.tv.data.remote.api

import com.nuvio.tv.data.repository.ParentalGuideRepository
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import retrofit2.Response

class ParentalGuideApiTest {

    @Test
    fun `missing voteCount in severityBreakdowns defaults to zero instead of failing parse`() = runTest {
        val json = """
            {
              "parentsGuide": [
                {
                  "category": "VIOLENCE",
                  "severityBreakdowns": [
                    { "severityLevel": "NONE", "voteCount": 2 },
                    { "severityLevel": "MODERATE", "voteCount": 14 },
                    { "severityLevel": "SEVERE" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val moshi = Moshi.Builder().build()
        val parsed = moshi.adapter(ImdbApiParentsGuideResponse::class.java).fromJson(json)
        assertNotNull(parsed)

        val breakdowns = parsed!!.parentsGuide!!.single().severityBreakdowns!!
        assertEquals(3, breakdowns.size)
        assertEquals(0, breakdowns[2].voteCount)

        val api = mockk<ParentalGuideApi>()
        coEvery { api.getParentsGuide("tt16995302") } returns Response.success(parsed)

        val repo = ParentalGuideRepository(api)
        val result = repo.getParentalGuide("tt16995302")
        assertNotNull(result)
        assertEquals("moderate", result?.violence)
    }
}
