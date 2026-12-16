package com.console.module.floatingwindow

import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingWindowConfigTest {

    @Test fun clamps_out_of_range_values() {
        val c = FloatingWindowConfig(widthDp = 50, heightDp = 5000).clamped()
        assertEquals(160, c.widthDp)
        assertEquals(2048, c.heightDp)
    }

    @Test fun clamps_lower_height() {
        val c = FloatingWindowConfig(widthDp = 9999, heightDp = 1).clamped()
        assertEquals(1024, c.widthDp)
        assertEquals(200, c.heightDp)
    }

    @Test fun keeps_in_range_values() {
        val c = FloatingWindowConfig(widthDp = 800, heightDp = 1200).clamped()
        assertEquals(800, c.widthDp)
        assertEquals(1200, c.heightDp)
    }
}
