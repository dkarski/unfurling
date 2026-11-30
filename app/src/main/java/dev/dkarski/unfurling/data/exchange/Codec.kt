package dev.dkarski.unfurling.data.exchange

import java.io.ByteArrayOutputStream
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/*
 * Exchange package, format version 1 (contract/EXCHANGE.md §3): the payload bytes, deflate-raw, and the
 * 9-byte header of a code. A file is exactly one code (count = 1, §1); QR codes are the same parts with count > 1.
 * Units follow the contract: package createdAt values are seconds, lastEdit/baseEdit milliseconds.
 */

const val FORMAT_VERSION = 1
const val HEADER = 9

/** Files above this are not ours (§5); the extreme package is about 28 KB. */
const val MAX_FILE_BYTES = 1_000_000

/** Bytes one shown code holds: version 25 at error correction L (§3, F1: laptop cameras read up to v25-L). */
const val QR_CAPACITY = 1273

/** "Larger code" for weak cameras: version 15 at L, modules about 1.5x larger, more codes in the loop. */
const val QR_CAPACITY_LARGE = 520

private val MAGIC = byteArrayOf(0x55, 0x46) // "UF"

/** Guard against a crafted package that inflates without end. */
private const val MAX_PAYLOAD_BYTES = 8_000_000

/** No habit spans more than two centuries of days. */
private const val MAX_DAYS = 73_000

enum class SenderKind { Kompakt, Web, Unknown }

/** [createdAt] in seconds since 1970; 0 = unknown founding date. [done] are local calendar days. */
data class PackageHabit(
    val id: String,
    val name: String,
    val icon: String?,
    val archived: Boolean,
    val createdAt: Long,
    val done: List<LocalDate>,
)

data class PackageClock(val lastEdit: Long, val baseEdit: Long)

data class PackageSettings(val clock: PackageClock, val values: Map<String, String>)

data class ExchangePackage(
    val senderKind: SenderKind,
    /** Seconds since 1970 on the sender's clock. */
    val createdAt: Long,
    val habitsClock: PackageClock,
    val habits: List<PackageHabit>,
    /** Always written by this app (§1); an older sender may leave it out. */
    val settings: PackageSettings?,
)

/** Why bytes were refused; the screen turns it into one sentence (§5). */
enum class ExchangeProblem { Foreign, Newer, Corrupt }

class ExchangeException(val problem: ExchangeProblem) : Exception("Exchange package refused: $problem")

private fun corrupt(): Nothing = throw ExchangeException(ExchangeProblem.Corrupt)

// --- bytes --------------------------------------------------------------------------------------------------------

private class Writer {
    private val out = ByteArrayOutputStream()
    fun u8(n: Int) = out.write(n and 0xff)
    fun varint(value: Long) {
        require(value >= 0) { "Not a varint: $value" }
        var n = value
        do {
            val low = (n and 0x7f).toInt()
            n = n ushr 7
            u8(low or (if (n > 0) 0x80 else 0))
        } while (n > 0)
    }
    fun raw(bytes: ByteArray) = out.write(bytes)
    fun text(s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        varint(bytes.size.toLong())
        raw(bytes)
    }
    fun bytes(): ByteArray = out.toByteArray()
}

private class Reader(private val b: ByteArray) {
    private var i = 0
    val atEnd get() = i >= b.size
    fun u8(): Int = if (i < b.size) b[i++].toInt() and 0xff else corrupt()
    fun take(n: Long): ByteArray {
        if (n < 0 || i + n > b.size) corrupt()
        return b.copyOfRange(i, i + n.toInt()).also { i += n.toInt() }
    }
    fun varint(): Long {
        var n = 0L
        var shift = 0
        while (true) {
            val byte = u8()
            if (shift > 56) corrupt() // beyond 63 bits: not a number we write
            n = n or ((byte and 0x7f).toLong() shl shift)
            if (byte and 0x80 == 0) return n
            shift += 7
        }
    }
    fun text(): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(take(varint())))
            .toString()
    } catch (_: CharacterCodingException) {
        corrupt()
    }
}

private fun uuidBytes(id: String): ByteArray {
    val uuid = UUID.fromString(id)
    return ByteArray(16) { i ->
        val word = if (i < 8) uuid.mostSignificantBits else uuid.leastSignificantBits
        (word ushr (8 * (7 - i % 8))).toByte()
    }
}

private fun uuidText(b: ByteArray): String {
    fun long(from: Int) = (from until from + 8).fold(0L) { acc, i -> (acc shl 8) or (b[i].toLong() and 0xff) }
    return UUID(long(0), long(8)).toString()
}

// --- payload ------------------------------------------------------------------------------------------------------

fun encodePayload(p: ExchangePackage): ByteArray {
    val out = Writer()
    out.u8(if (p.senderKind == SenderKind.Kompakt) 1 else 2)
    out.varint(p.createdAt)

    val habits = Writer()
    habits.varint(p.habitsClock.lastEdit)
    habits.varint(p.habitsClock.baseEdit)
    habits.varint(p.habits.size.toLong())
    for (h in p.habits) {
        val days = h.done.map { it.toEpochDay() }.toSortedSet()
        val first = days.firstOrNull() ?: 0L
        val count = if (days.isEmpty()) 0 else (days.last() - first + 1).toInt()
        val bits = ByteArray((count + 7) / 8)
        for (d in days) {
            val i = (d - first).toInt()
            bits[i shr 3] = (bits[i shr 3].toInt() or (1 shl (i and 7))).toByte()
        }
        habits.raw(uuidBytes(h.id))
        habits.text(h.name)
        habits.text(h.icon ?: "")
        habits.u8(if (h.archived) 1 else 0)
        habits.varint(h.createdAt)
        habits.varint(first)
        habits.varint(count.toLong())
        habits.raw(bits)
    }
    section(out, 1, habits.bytes())

    p.settings?.let { settings ->
        val s = Writer()
        s.varint(settings.clock.lastEdit)
        s.varint(settings.clock.baseEdit)
        val entries = settings.values.entries.sortedBy { it.key }
        s.varint(entries.size.toLong())
        for ((k, v) in entries) {
            s.text(k)
            s.text(v)
        }
        section(out, 2, s.bytes())
    }
    return out.bytes()
}

private fun section(out: Writer, type: Int, body: ByteArray) {
    out.u8(type)
    out.varint(body.size.toLong())
    out.raw(body)
}

fun decodePayload(bytes: ByteArray): ExchangePackage {
    val r = Reader(bytes)
    val kind = when (r.u8()) {
        1 -> SenderKind.Kompakt
        2 -> SenderKind.Web
        else -> SenderKind.Unknown
    }
    val createdAt = r.varint()
    var habitsClock: PackageClock? = null
    val habits = mutableListOf<PackageHabit>()
    var settings: PackageSettings? = null
    while (!r.atEnd) {
        val type = r.u8()
        val s = Reader(r.take(r.varint()))
        when (type) {
            1 -> {
                habitsClock = PackageClock(s.varint(), s.varint())
                habits.clear()
                val count = s.varint()
                val ids = HashSet<String>()
                for (n in 0 until count) {
                    val id = uuidText(s.take(16))
                    val name = s.text()
                    val icon = s.text().ifEmpty { null }
                    val flags = s.u8()
                    val habitCreatedAt = s.varint()
                    val first = s.varint()
                    val days = s.varint()
                    if (days > MAX_DAYS || !ids.add(id) || name.isBlank()) corrupt()
                    val bits = s.take((days + 7) / 8)
                    val done = buildList {
                        for (i in 0 until days.toInt()) {
                            if ((bits[i shr 3].toInt() shr (i and 7)) and 1 == 1) add(LocalDate.ofEpochDay(first + i))
                        }
                    }
                    habits += PackageHabit(id, name, icon, flags and 1 == 1, habitCreatedAt, done)
                }
            }
            2 -> {
                val clock = PackageClock(s.varint(), s.varint())
                val count = s.varint()
                val values = LinkedHashMap<String, String>()
                for (n in 0 until count) values[s.text()] = s.text()
                settings = PackageSettings(clock, values)
            }
            // An unknown section is skipped (§3).
        }
    }
    return ExchangePackage(kind, createdAt, habitsClock ?: corrupt(), habits, settings)
}

// --- body, parts, file --------------------------------------------------------------------------------------------

fun deflate(payload: ByteArray): ByteArray {
    val deflater = Deflater(9, true)
    try {
        deflater.setInput(payload)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        return out.toByteArray()
    } finally {
        deflater.end()
    }
}

fun inflate(body: ByteArray): ByteArray {
    val inflater = Inflater(true)
    try {
        inflater.setInput(body)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (!inflater.finished()) {
            val n = inflater.inflate(buffer)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) corrupt() // truncated body
            out.write(buffer, 0, n)
            if (out.size() > MAX_PAYLOAD_BYTES) corrupt()
        }
        return out.toByteArray()
    } catch (_: DataFormatException) {
        corrupt()
    } finally {
        inflater.end()
    }
}

fun crc32(bytes: ByteArray): Long = CRC32().apply { update(bytes) }.value

/** The body split into equal parts, each with the 9-byte header (§3). [capacity] = bytes one code holds. */
fun toParts(body: ByteArray, capacity: Int): List<ByteArray> {
    val room = capacity - HEADER
    val count = maxOf(1, (body.size + room - 1) / room)
    require(count <= 255) { "Package too large for codes" }
    val size = (body.size + count - 1) / count
    val id = crc32(body)
    return List(count) { i ->
        val chunk = body.copyOfRange(minOf(i * size, body.size), minOf((i + 1) * size, body.size))
        byteArrayOf(
            MAGIC[0], MAGIC[1], FORMAT_VERSION.toByte(),
            (id ushr 24).toByte(), (id ushr 16).toByte(), (id ushr 8).toByte(), id.toByte(),
            i.toByte(), count.toByte(),
        ) + chunk
    }
}

private fun ByteArray.u(i: Int) = this[i].toInt() and 0xff
private fun ByteArray.packageId(): Long = (u(3).toLong() shl 24) or (u(4).toLong() shl 16) or (u(5).toLong() shl 8) or u(6).toLong()

/**
 * Collects parts in any order, ignores repeats, other packages and index >= count (room for mixed parts, §3), and gives
 * the payload once all parts are there and the CRC agrees.
 */
class PartCollector {
    private var id: Long? = null
    private var count = 0
    private val parts = HashMap<Int, ByteArray>()

    /** Throws [ExchangeException] for a foreign or newer code; returns the payload when complete, else null. */
    fun add(part: ByteArray): ByteArray? {
        if (part.size < HEADER || part[0] != MAGIC[0] || part[1] != MAGIC[1]) throw ExchangeException(ExchangeProblem.Foreign)
        if (part.u(2) > FORMAT_VERSION) throw ExchangeException(ExchangeProblem.Newer)
        if (part.u(2) == 0) throw ExchangeException(ExchangeProblem.Foreign)
        val partId = part.packageId()
        val index = part.u(7)
        val partCount = part.u(8)
        if (partCount == 0) throw ExchangeException(ExchangeProblem.Foreign)
        if (id == null) {
            id = partId
            count = partCount
        }
        // The same package split anew (the sender chose a larger code): start over with the new parts.
        if (partId == id && partCount != count) {
            count = partCount
            parts.clear()
        }
        if (partId != id || index >= partCount) return null
        parts[index] = part.copyOfRange(HEADER, part.size)
        if (parts.size < count) return null

        val out = ByteArrayOutputStream()
        for (i in 0 until count) out.write(parts.getValue(i))
        val body = out.toByteArray()
        if (crc32(body) != id) {
            reset()
            corrupt()
        }
        return inflate(body)
    }

    /** These parts belong to another package than the one being gathered (the sender opened Show code again). */
    fun isOther(part: ByteArray): Boolean = id != null && part.size >= HEADER && part.packageId() != id

    /** The share of the package read, 0..1. */
    val progress: Float get() = if (count == 0) 0f else parts.size.toFloat() / count

    /** How many parts were read and how many there are (0 before the first part). */
    val read: Int get() = parts.size
    val total: Int get() = count

    fun reset() {
        id = null
        count = 0
        parts.clear()
    }
}

/** The codes of a package (§3): one when it fits, else equal parts shown in a loop. */
fun packageToParts(p: ExchangePackage, capacity: Int = QR_CAPACITY): List<ByteArray> =
    toParts(deflate(encodePayload(p)), capacity)

/** File bytes (§1): one part holding the whole body. */
fun packageToFile(p: ExchangePackage): ByteArray {
    val body = deflate(encodePayload(p))
    return toParts(body, body.size + HEADER).single()
}

/** Reads a file: one complete part, at most [MAX_FILE_BYTES]; anything else is refused with a reason. */
fun packageFromFile(bytes: ByteArray): ExchangePackage {
    if (bytes.size > MAX_FILE_BYTES) throw ExchangeException(ExchangeProblem.Foreign)
    if (bytes.size >= HEADER && bytes[0] == MAGIC[0] && bytes[1] == MAGIC[1] && bytes.u(2) <= FORMAT_VERSION && bytes.u(8) != 1) {
        throw ExchangeException(ExchangeProblem.Foreign)
    }
    val payload = PartCollector().add(bytes) ?: throw ExchangeException(ExchangeProblem.Foreign)
    return decodePayload(payload)
}
