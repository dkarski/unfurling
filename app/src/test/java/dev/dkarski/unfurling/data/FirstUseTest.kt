package dev.dkarski.unfurling.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstUseTest {
    @Test fun `existing or archived habits never trigger the introduction`() {
        val state = FirstUse()
        state.initialize(1)
        state.initialize(0)
        state.added()
        assertEquals("used", state.state)
    }
    @Test fun `successful first addition offers the tip until local dismissal`() {
        var saved: String? = null
        val state = FirstUse({ saved }, { saved = it })
        state.initialize(0)
        assertEquals("new", state.state)
        state.added()
        assertEquals("pending", FirstUse({ saved }).state)
        state.dismiss()
        val restarted = FirstUse({ saved })
        restarted.initialize(0)
        restarted.added()
        assertEquals("dismissed", restarted.state)
    }
    @Test fun `saving a second habit ends the tip for good`() {
        var saved: String? = null
        val state = FirstUse({ saved }, { saved = it })
        state.initialize(0)
        state.added()
        assertEquals("pending", state.state)
        state.added()
        assertEquals("dismissed", FirstUse({ saved }).state)
    }
    @Test fun `an update with an active tip and two habits drops the tip`() {
        val state = FirstUse({ "pending" })
        state.initialize(1)
        assertEquals("pending", state.state)
        state.initialize(2)
        assertEquals("dismissed", state.state)
    }
    @Test fun `an imported nonempty journal is not a first addition`() {
        val state = FirstUse()
        state.initialize(0)
        state.initialize(2)
        state.added()
        assertEquals("used", state.state)
    }
}
