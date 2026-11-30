package dev.dkarski.unfurling.ui

import dev.dkarski.unfurling.data.exchange.*
import org.junit.Assert.*
import org.junit.Test

class ScanSessionTest {
    private fun sample() = javaClass.classLoader!!.getResourceAsStream("contract/medium.unfurling")!!.use { packageFromFile(it.readBytes()) }
    @Test fun `out of order repeats and unrelated codes never complete a partial journal`() {
        val p = sample()
        val parts = packageToParts(p)
        val other = packageToParts(p.copy(createdAt = p.createdAt + 1))
        val session = ScanSession(0)
        assertNull(session.accept(QrReading(parts[2], true), 100))
        assertNull(session.accept(QrReading(parts[2], true), 200))
        assertEquals(1, session.progress(200).read)
        assertNull(session.accept(QrReading(other[0], true), 300))
        assertEquals(1, session.progress(300).read)
        assertNull(session.accept(QrReading(parts[0], true), 400))
        val complete = session.accept(QrReading(parts[1], true), 500)
        assertEquals(p, decodePayload(complete!!))
    }
    @Test fun `a resized package restarts and only its complete new division is returned`() {
        val p = sample()
        val session = ScanSession(0)
        session.accept(QrReading(packageToParts(p)[0], true), 100)
        val larger = packageToParts(p, QR_CAPACITY_LARGE)
        var payload: ByteArray? = null
        larger.forEachIndexed { i, part ->
            payload = session.accept(QrReading(part, true), 200L + i * 100)
            if (i != larger.lastIndex) assertNull(payload)
        }
        assertEquals(p, decodePayload(payload!!))
    }
    @Test fun `corrupt and foreign codes are reported without a payload`() {
        val session = ScanSession(0)
        assertNull(session.accept(QrReading("foreign".toByteArray(), true), 1))
        assertEquals(ExchangeProblem.Foreign, session.progress(1).problem)
        val file = packageToFile(sample()).also { it[it.lastIndex] = (it.last() + 1).toByte() }
        assertNull(session.accept(QrReading(file, true), 2))
        assertEquals(ExchangeProblem.Corrupt, session.progress(2).problem)
        assertEquals(0, session.progress(2).read)
    }
    @Test fun `hints wait for aiming and a stalled transfer can follow a new sender`() {
        val blank = ScanSession(0)
        assertEquals(ScanHint.Looking, blank.progress(8000).hint)
        assertEquals(ScanHint.NoCode, blank.progress(8001).hint)
        blank.accept(QrReading(null, true), 1000)
        assertEquals(ScanHint.Unreadable, blank.progress(4001).hint)
        val p = sample()
        val session = ScanSession(0)
        session.accept(QrReading(packageToParts(p)[0], true), 100)
        assertEquals(ScanHint.Stalled, session.progress(9000).hint)
        val other = packageToParts(p.copy(createdAt = p.createdAt + 1))
        session.accept(QrReading(other[2], true), 9000)
        assertEquals(1, session.progress(9000).read)
        assertNull(session.accept(QrReading(other[0], true), 9100))
        assertNotNull(session.accept(QrReading(other[1], true), 9200))
    }
    @Test fun `extreme transfer reports every percentage and retains progress during a stall`() {
        val p = javaClass.classLoader!!.getResourceAsStream("contract/extreme.unfurling")!!.use { packageFromFile(it.readBytes()) }
        val parts = packageToParts(p)
        assertEquals(19, parts.size)
        val session = ScanSession(0)
        assertEquals(0, session.progress(0).percent)
        parts.forEachIndexed { i, part ->
            session.accept(QrReading(part, true), (i + 1) * 2000L)
            val progress = session.progress((i + 1) * 2000L)
            assertEquals((i + 1) * 100 / parts.size, progress.percent)
            session.accept(QrReading(part, true), (i + 1) * 2000L + 100)
            assertEquals(progress.percent, session.progress((i + 1) * 2000L + 100).percent)
            if (i == 8) {
                val stalled = session.progress(100_000)
                assertEquals(ScanHint.Stalled, stalled.hint)
                assertEquals(47, stalled.percent)
            }
        }
        assertEquals(100, session.progress(40_000).percent)
    }

}
