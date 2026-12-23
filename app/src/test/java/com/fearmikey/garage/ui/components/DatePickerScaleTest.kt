package com.fearmikey.garage.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** D21: the date picker is scaled to fit windows narrower than its fixed 360 dp layout. */
class DatePickerScaleTest {
    @Test
    fun `default display size keeps full size`() {
        assertEquals(1f, datePickerScale(411f), 0.0001f)
        assertEquals(1f, datePickerScale(384f), 0.0001f)
    }

    @Test
    fun `larger display size shrinks to fit with margins`() {
        // 1440 px at 680 dpi (one "Display size" step up on a 360 dp phone) is ~339 dp wide.
        val scale = datePickerScale(338.8f)
        assertEquals((338.8f - 24f) / 360f, scale, 0.0001f)
        assert(scale * 360f <= 338.8f - 24f + 0.01f)
    }

    @Test
    fun `never below half size`() {
        assertEquals(0.5f, datePickerScale(100f), 0.0001f)
    }
}
