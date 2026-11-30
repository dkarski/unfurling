package dev.dkarski.unfurling.ui

import dev.dkarski.unfurling.data.exchange.ExchangeException
import dev.dkarski.unfurling.data.exchange.ExchangeProblem
import dev.dkarski.unfurling.data.exchange.PartCollector

enum class ScanHint { Looking, Unreadable, NoCode, Stalled }
data class ScanProgress(val read: Int, val total: Int, val hint: ScanHint, val problem: ExchangeProblem?) {
    val percent: Int get() = if (total > 0) (read * 100 / total).coerceIn(0, 100) else 0
}

/** Only in memory: leaving discards parts. A whole, CRC-checked payload still needs the normal import question. */
class ScanSession(private val startedAt: Long) {
    private val collector = PartCollector()
    private var progressAt = startedAt
    private var seenAt: Long? = null
    private var problem: ExchangeProblem? = null
    private var interval = QR_FRAME_MS
    private fun stalled(now: Long) = collector.read > 0 && now - progressAt > collector.total * interval + 2000

    @Synchronized fun accept(reading: QrReading, now: Long): ByteArray? {
        if (reading.seen && seenAt == null) seenAt = now
        val bytes = reading.bytes ?: return null
        if (bytes.size >= 9 && bytes[0] == 0x55.toByte() && bytes[1] == 0x46.toByte() && collector.isOther(bytes) && stalled(now)) {
            collector.reset()
        }
        val before = collector.read
        val total = collector.total
        return try {
            val payload = collector.add(bytes)
            if (collector.read != before || collector.total != total) {
                if (before > 0 && now > progressAt) interval = (now - progressAt).coerceIn(500, 5000)
                progressAt = now
                problem = null
            }
            payload
        } catch (error: ExchangeException) {
            problem = error.problem
            null
        }
    }

    @Synchronized fun progress(now: Long): ScanProgress = ScanProgress(collector.read, collector.total, when {
        stalled(now) -> ScanHint.Stalled
        collector.read > 0 -> ScanHint.Looking
        seenAt != null && now - seenAt!! > 3000 -> ScanHint.Unreadable
        now - startedAt > 8000 -> ScanHint.NoCode
        else -> ScanHint.Looking
    }, problem)
}
