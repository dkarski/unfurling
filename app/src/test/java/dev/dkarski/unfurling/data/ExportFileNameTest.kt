package dev.dkarski.unfurling.data

import dev.dkarski.unfurling.data.exchange.exportFileName
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportFileNameTest {
    @Test fun `local date and minute match the web export convention`() {
        assertEquals("unfurling-2026-01-02-0304.unfurling", exportFileName(LocalDateTime.of(2026, 1, 2, 3, 4, 59)))
        assertEquals("unfurling-2027-01-01-0000.unfurling", exportFileName(LocalDateTime.of(2027, 1, 1, 0, 0)))
    }
}
