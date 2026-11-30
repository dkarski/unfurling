package dev.dkarski.unfurling.ui.style

import org.junit.Assert.assertEquals
import org.junit.Test

class AppStyleTest {
    @Test
    fun `saved names come back`() = Scale.entries.forEach { assertEquals(it, savedOr(it.name, Scale.S)) }

    @Test
    fun `an unknown or missing name is the default`() {
        assertEquals(Scale.L, savedOr("XL", Scale.L)) // removed in K2
        assertEquals(DoneMark.Fill, savedOr(null, DoneMark.Fill))
    }
}
