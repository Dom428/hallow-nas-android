// 1.3: how long the app's own work takes on the JVM with a big made-up NAS: 40 containers over 24 hours (288 points each, with gaps)
// on the Graphs page, and a status with 60 containers read back from the phone's settings on every change the app hears about. One
// redraw of the Graphs page is everything it shows (scales, words, the runs of each line it draws, the busiest container first). The
// numbers go to the test's output (and build/speed.txt) to compare versions; the only hard limit is a generous one so a slow machine
// never fails it. Made-up names and numbers only; no NAS is contacted.
package com.hallow.nas.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

object BigNas {
    private fun series(seed: Int, scale: Double) = (0 until 288).joinToString(",", "[", "]") { i -> if ((i + seed) % 47 < 3) "null" else "%.2f".format(java.util.Locale.ROOT, scale * (1 + Math.sin((i + seed) / 9.0))) }
    val history: String = """{"range":"24h","stepSeconds":300,"times":[${(0 until 288).joinToString(",") { (1_800_000_000L + it * 300).toString() }}],
        "host":{"cpu":${series(1, 20.0)},"mem":${series(2, 40.0)},"rxBps":${series(3, 2e6)},"txBps":${series(4, 5e5)}},
        "containers":[${(0 until 40).joinToString(",") { """{"name":"made-up-app-$it","cpu":${series(it * 5, 1.0 + it % 7)},"memBytes":${series(it * 3, 1e8 * (1 + it % 5))}}""" }}]}"""
    val status: String = """{"agent":"Hallow NAS agent","version":"1.1","features":["history","storage","alerts-centre","logs-since"],"fullPercent":85,
        "host":{"uptime":123456,"cpu":12.5,"mem":40.1,"temp":41},
        "volumes":[{"name":"volume1","usedBytes":1200000000000,"totalBytes":4000000000000,"growthBytesPerDay":2000000000}],
        "drives":[{"name":"Drive 1","model":"Made-up 4TB","temp":38,"health":"good"},{"name":"Drive 2","model":"Made-up 4TB","temp":39,"health":"good"}],
        "containers":[${(0 until 60).joinToString(",") { """{"name":"made-up-app-$it","image":"example/app$it:latest","state":"running","health":"healthy","startedAt":"2026-12-01T10:00:00Z","hallow":${it < 3},"updateAvailable":${it % 9 == 0},"protected":false,"canRollback":true}""" }}],
        "services":[{"id":"agent","version":"1.1","latest":"1.1","healthy":true}],
        "backups":[{"kind":"photos","lastWrite":1800000000000,"sizeBytes":5000000000}],
        "alerts":[${(0 until 20).joinToString(",") { """{"id":"a$it","level":"${if (it % 3 == 0) "info" else "warning"}","kind":"container","text":"Made-up alert $it","since":1800000000}""" }}]}"""
}

class SpeedTest {
    private fun ms(times: Int, f: () -> Unit): Double { val t0 = System.nanoTime(); repeat(times) { f() }; return (System.nanoTime() - t0) / 1e6 / times }

    @Test fun graphsAndStatus() {
        val h = History.parse(BigNas.history)
        val page = Redraw(h)
        val first = ms(1) { page.redraw() }
        repeat(20) { page.redraw() }
        val again = ms(50) { page.redraw() }
        val s = Settings(MemoryKv()); s.statusJson = BigNas.status
        val st1 = ms(1) { s.status() }
        repeat(50) { s.status() }
        val st = ms(200) { s.status() }
        val line = "graphs of ${h.containers.size} containers: first redraw %.2f ms, later %.3f ms each; saved status read %.2f ms first, %.3f ms later".format(first, again, st1, st)
        println("SPEED $line")
        File("build").mkdirs(); File("build/speed.txt").appendText(line + "\n")
        assertTrue(line, again < 5_000)
    }
}

/** one redraw of the Graphs page: what it works out (1.3: once per answer, kept with the page) and the runs each line draws */
class Redraw(private val h: History) {
    private var kept: GraphsPage? = null
    fun redraw() {
        val g = kept ?: GraphsPage(h).also { kept = it }
        var n = g.cpuChart.desc.length + g.memChart.desc.length + g.netDesc.length + g.rx.segments.size + g.tx.segments.size + g.cpu.segments.size + g.mem.segments.size
        for (c in g.containers) n += c.cpuChart.desc.length + c.memChart.line.length + c.cpu.segments.size + c.mem.segments.size
        check(n > 0)
    }
}

class GraphsPageTest {
    /** 1.3 works the page out once: the same words, scales and order as 1.2 worked out on every redraw */
    @Test fun sameAsBefore() {
        val h = History.parse(BigNas.history)
        val g = GraphsPage(h)
        val pct: (Double) -> String = { Format11.pct(it) }; val rate: (Double) -> String = { Format11.rate(it) }; val bytes: (Double) -> String = { Format.bytes(Math.round(it)) }
        org.junit.Assert.assertEquals(Graph.describe("CPU use", h.range, h.cpu, pct), g.cpuChart.desc)
        org.junit.Assert.assertEquals(Graph.line(h.mem, pct), g.memChart.line)
        org.junit.Assert.assertEquals(Graph.top(h.cpu.filterNotNull().max(), true), g.cpuChart.top, 0.0)
        org.junit.Assert.assertEquals(Graph.describe("Network in (received)", h.range, h.rxBps, rate) + ". " + Graph.describe("Network out (sent)", h.range, h.txBps, rate), g.netDesc)
        org.junit.Assert.assertEquals("Out: " + Graph.line(h.txBps, rate), g.txLine)
        org.junit.Assert.assertEquals(h.containers.sortedByDescending { Graph.stats(it.cpu)?.avg ?: -1.0 }.map { it.name }, g.containers.map { it.name })
        for ((c, x) in h.containers.associateBy { it.name }.let { m -> g.containers.map { m.getValue(it.name) to it } }) {
            org.junit.Assert.assertEquals(Graph.describe("${c.name} memory", h.range, c.memBytes, bytes), x.memChart.desc)
            org.junit.Assert.assertEquals(Graph.topBytes(c.memBytes.filterNotNull().maxOrNull() ?: 0.0), x.memChart.top, 0.0)
            org.junit.Assert.assertEquals(Graph.segments(c.cpu), x.cpu.segments)
        }
        val empty = GraphsPage(History.parse("""{"range":"7d","stepSeconds":3600,"times":[1,2],"host":{"cpu":[null,null]},"containers":[{"name":"x","cpu":[null,null]}]}"""))
        org.junit.Assert.assertEquals(Graph.describe("CPU use", "7d", listOf(null, null), pct), empty.cpuChart.desc)
        org.junit.Assert.assertEquals("Nothing recorded yet", empty.containers.single().cpuChart.line)
    }

    @Test fun aNewStatusIsReadAgain() {
        val s = Settings(MemoryKv())
        s.statusJson = """{"version":"1.1","containers":[{"name":"a"}]}"""
        val a = s.status()!!
        org.junit.Assert.assertSame(a, s.status())
        s.statusJson = """{"version":"1.1","containers":[{"name":"b"}]}"""
        org.junit.Assert.assertEquals("b", s.status()!!.containers.single().name)
        s.statusJson = "not json"; org.junit.Assert.assertNull(s.status())
        s.statusJson = null; org.junit.Assert.assertNull(s.status())
    }
}
