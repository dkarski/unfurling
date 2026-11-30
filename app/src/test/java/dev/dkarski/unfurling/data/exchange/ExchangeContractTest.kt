package dev.dkarski.unfurling.data.exchange

import java.io.File
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The shared samples of contract/EXCHANGE.md (copies in test resources/contract). */
class ExchangeContractTest {
    private fun resource(path: String): File = File(javaClass.classLoader!!.getResource("contract/$path")!!.toURI())
    private fun bytes(path: String) = resource(path).readBytes()

    private fun fromJson(name: String): ExchangePackage {
        val o = JSONObject(resource("$name.json").readText())
        fun clock(c: JSONObject) = PackageClock(c.getLong("lastEdit"), c.getLong("baseEdit"))
        val h = o.getJSONObject("habits")
        val list = h.getJSONArray("list")
        val settings = o.optJSONObject("settings")
        return ExchangePackage(
            senderKind = if (o.getString("senderKind") == "kompakt") SenderKind.Kompakt else SenderKind.Web,
            createdAt = o.getLong("createdAt"),
            habitsClock = clock(h),
            habits = List(list.length()) { i ->
                val x = list.getJSONObject(i)
                val done = x.getJSONArray("done")
                PackageHabit(
                    x.getString("id"), x.getString("name"), if (x.isNull("icon")) null else x.getString("icon"),
                    x.getBoolean("archived"), x.getLong("createdAt"), List(done.length()) { LocalDate.parse(done.getString(it)) },
                )
            },
            settings = settings?.let { s ->
                val v = s.getJSONObject("values")
                PackageSettings(clock(s), v.keys().asSequence().associateWith { v.getString(it) })
            },
        )
    }

    private fun parts(dir: String, prefix: String = "part-") =
        resource(dir).listFiles()!!.filter { it.name.startsWith(prefix) && it.name.endsWith(".bin") }.sortedBy { it.name }.map { it.readBytes() }

    @Test fun `payload bytes match the contract samples both ways`() {
        for (name in listOf("sample", "large")) {
            val expected = fromJson(name)
            assertEquals(expected, decodePayload(bytes("$name/payload.bin")))
            assertArrayEquals(bytes("$name/payload.bin"), encodePayload(expected))
        }
    }

    @Test fun `deflate gives the same body as the reference`() {
        for (name in listOf("sample", "large")) assertArrayEquals(bytes("$name/body.bin"), deflate(bytes("$name/payload.bin")))
    }

    @Test fun `parts are read in any order and give the sample state`() {
        for ((dir, prefix) in listOf("sample" to "part-", "large" to "part-", "large" to "partV40-")) {
            val collector = PartCollector()
            val shuffled = parts(dir, prefix).reversed()
            var payload: ByteArray? = null
            shuffled.forEachIndexed { i, part ->
                payload = collector.add(part)
                if (i < shuffled.lastIndex) assertNull(payload)
                collector.add(part) // a repeat changes nothing
            }
            assertEquals(fromJson(dir), decodePayload(payload!!))
        }
    }

    @Test fun `our parts equal the reference parts`() {
        val large = fromJson("large")
        val ours = packageToParts(large)
        val reference = parts("large")
        assertEquals(reference.size, ours.size)
        ours.zip(reference).forEach { (a, b) -> assertArrayEquals(b, a) }
    }

    @Test fun `files are read and written as one part`() {
        for (name in listOf("medium.unfurling", "extreme.unfurling")) {
            val read = packageFromFile(bytes(name))
            assertTrue(read.habits.isNotEmpty())
            assertEquals(read, packageFromFile(packageToFile(read)))
        }
    }

    @Test fun `foreign, newer and damaged bytes are refused with their reason`() {
        fun problem(bytes: ByteArray) = try {
            packageFromFile(bytes); fail("accepted"); null
        } catch (e: ExchangeException) {
            e.problem
        }
        val file = bytes("medium.unfurling")
        assertEquals(ExchangeProblem.Foreign, problem("hello".toByteArray()))
        assertEquals(ExchangeProblem.Foreign, problem(ByteArray(MAX_FILE_BYTES + 1)))
        assertEquals(ExchangeProblem.Newer, problem(file.copyOf().also { it[2] = 2 }))
        assertEquals(ExchangeProblem.Corrupt, problem(file.copyOf().also { it[it.size - 3] = (it[it.size - 3] + 1).toByte() }))
        assertEquals(ExchangeProblem.Foreign, problem(parts("large").first())) // one code of several is not a file
    }

    @Test fun `a package split anew starts the collection over`() {
        val large = fromJson("large")
        val small = packageToParts(large, QR_CAPACITY_LARGE)
        val big = packageToParts(large)
        val collector = PartCollector()
        assertNull(collector.add(small[0]))
        var payload: ByteArray? = null
        big.forEach { payload = collector.add(it) }
        assertEquals(large, decodePayload(payload!!))
    }
}
