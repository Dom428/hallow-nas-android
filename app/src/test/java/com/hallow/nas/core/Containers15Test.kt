// 1.5: the Containers tab's search and filters, only the actions your NAS will take, why a container stopped, the alerts centre's
// 7 / 30 days, and Forget removing this phone from your NAS (against a made-up agent on 127.0.0.1). Made-up data only.
package com.hallow.nas.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

class Containers15Test {
    private fun c(name: String, state: String = "running", health: String? = null, hallow: Boolean = false, update: Boolean? = null, protected: Boolean = false,
                  exit: Int? = null, oom: Boolean = false, self: Boolean = false, project: String? = null, image: String = "made-up/$name:1", rollback: Boolean? = null) =
        Container(name, image, state, health, null, hallow, update, protected, rollback, exit, oom, self, project)

    private val list = listOf(
        c("hallow-places", hallow = true), c("hallow-nas-agent", hallow = true, protected = true, self = true),
        c("media-server", update = true, project = "media"), c("photo-sync", "exited", exit = 1),
        c("backup-job", "exited", exit = 0), c("dashboard", health = "unhealthy"), c("worker", "exited", exit = 137, oom = true),
        c("cloudflared", protected = true, image = "cloudflare/cloudflared:latest"), c("loop", "restarting"))

    @Test fun parsesTheNewFieldsAndOlderAgentsReadAsBefore() {
        val s = Status.parse("""{"agent":"a","version":"1.1","containers":[
            {"name":"w","image":"i","state":"exited","exitCode":137,"oomKilled":true,"self":false,"composeProject":"media"},
            {"name":"agent","image":"hallow-nas-agent:1.1","state":"running","exitCode":0,"protected":true,"self":true},
            {"name":"old","image":"i","state":"exited"}]}""")
        val (w, agent, old) = s.containers
        assertEquals(137, w.exitCode); assertTrue(w.oomKilled); assertEquals("media", w.project); assertFalse(w.self)
        assertTrue(agent.self); assertEquals(0, agent.exitCode)
        assertNull(old.exitCode); assertFalse(old.oomKilled); assertNull(old.project); assertNull(StopWords.of(old))
    }

    @Test fun filtersAndCounts() {
        val n = Find.counts(list)
        assertEquals(9, n[Find.ALL]); assertEquals(5, n[Find.RUNNING]); assertEquals(4, n[Find.STOPPED]); assertEquals(1, n[Find.UPDATES])
        // unhealthy, restarting, an error exit and out of memory - not a clean exit 0
        assertEquals(listOf("photo-sync", "dashboard", "worker", "loop"), Find.apply(list, Find.LOOK, "").map { it.name })
        assertFalse(Find.needsLook(c("x", "exited", exit = 143)))
        assertEquals(listOf("media-server"), Find.apply(list, Find.UPDATES, "").map { it.name })
    }

    @Test fun searchFindsNameImageOrProjectInAnyCaseWithEveryWord() {
        assertEquals(listOf("hallow-places", "hallow-nas-agent"), Find.apply(list, Find.ALL, "HALLOW").map { it.name })
        assertEquals(listOf("cloudflared"), Find.apply(list, Find.ALL, "cloudflare/").map { it.name })
        assertEquals(listOf("media-server"), Find.apply(list, Find.ALL, " media  server ").map { it.name })
        assertEquals(listOf("media-server"), Find.apply(list, Find.RUNNING, "media").map { it.name })
        assertTrue(Find.apply(list, Find.STOPPED, "media").isEmpty())
        assertEquals(list, Find.apply(list, Find.ALL, "   "))
    }

    @Test fun summaryAndWhichFiltersShow() {
        assertEquals("9 containers", Find.summary(9, 9, Find.ALL, ""))
        assertEquals("3 of 9 containers", Find.summary(3, 9, Find.STOPPED, ""))
        assertEquals("No containers match \"zzz\"", Find.summary(0, 9, Find.ALL, " zzz "))
        assertEquals("No containers match \"zzz\" in Stopped", Find.summary(0, 9, Find.STOPPED, "zzz"))
        assertEquals("No containers are updates right now", Find.summary(0, 9, Find.UPDATES, ""))
        val calm = Find.counts(listOf(c("a"), c("b")))
        assertEquals(listOf(Find.ALL, Find.RUNNING), Find.shown(calm, Find.ALL).map { it.first })
        assertEquals(listOf(Find.ALL, Find.RUNNING, Find.UPDATES), Find.shown(calm, Find.UPDATES).map { it.first })   // the chosen one stays
    }

    @Test fun onlyTheActionsYourNasWillTake() {
        val all = listOf("restart", "stop", "check-update", "update", "rollback")
        assertEquals(all, Allowed.actions(c("media"), readOnly = false))
        assertEquals(listOf("restart", "start", "check-update", "update", "rollback"), Allowed.actions(c("m", "exited"), false))
        assertEquals(listOf("restart", "stop", "check-update", "update"), Allowed.actions(c("m", rollback = false), false))
        assertEquals(listOf("check-update"), Allowed.actions(c("cf", protected = true), false))
        assertEquals(listOf("check-update"), Allowed.actions(c("agent", self = true), false))
        assertEquals(listOf("check-update"), Allowed.actions(c("media"), readOnly = true))
        assertEquals(listOf("restart", "stop", "check-update"), Allowed.actions(c("hallow-places", hallow = true, update = true), false))
        assertTrue(Allowed.why(c("agent", self = true, protected = true), false)!!.contains("agent itself"))
        assertTrue(Allowed.why(c("cf", protected = true), false)!!.startsWith("Protected"))
        assertTrue(Allowed.why(c("m"), true)!!.contains("read-only"))
        assertTrue(Allowed.why(c("hallow-places", hallow = true), false)!!.contains("Hallow NAS on your PC"))
        assertNull(Allowed.why(c("m"), false))
        assertTrue(Allowed.canUpdate(c("m", update = true), false))
        assertFalse(Allowed.canUpdate(c("m", update = true), true))
        assertFalse(Allowed.canUpdate(c("hallow-places", hallow = true, update = true), false))
        assertFalse(Allowed.canUpdate(c("m", update = false), false))
    }

    @Test fun whyItStopped() {
        assertNull(StopWords.of(c("m")))
        assertTrue(StopWords.of(c("w", "exited", exit = 137, oom = true))!!.startsWith("It ran out of memory"))
        assertEquals("It finished normally (exit code 0)", StopWords.of(c("w", "exited", exit = 0)))
        assertTrue(StopWords.of(c("w", "exited", exit = 143))!!.contains("asked to stop"))
        assertTrue(StopWords.of(c("w", "exited", exit = 137))!!.contains("by force"))
        assertTrue(StopWords.of(c("w", "exited", exit = 2))!!.contains("exit code 2"))
        assertEquals("Out of memory", StopWords.short(c("w", "exited", exit = 137, oom = true)))
        assertEquals("Exit code 1", StopWords.short(c("w", "exited", exit = 1)))
        assertNull(StopWords.short(c("w", "exited", exit = 0))); assertNull(StopWords.short(c("w", "paused")))
    }

    @Test fun centreDays() {
        assertEquals(30, CentreDays.of("30")); assertEquals(7, CentreDays.of("7")); assertEquals(7, CentreDays.of(null)); assertEquals(7, CentreDays.of("365"))
        assertEquals(listOf("7", "30"), CentreDays.CHOICES.map { it.first })
        assertTrue(CentreDays.shownMax(30) > CentreDays.shownMax(7))
    }

    // ------------------------------------------------------------------ forget: removing this phone from a made-up agent
    private var server: MiniHttp? = null
    @After fun down() { server?.stop() }

    private fun agent(answer: (Exchange) -> Unit): String { val s = MiniHttp(answer); server = s; return "http://127.0.0.1:${s.port}" }

    @Test fun forgetAsksTheNasToRemoveOnlyThisPhoneSigned() {
        val seen = ArrayList<String>()
        val base = agent { x ->
            seen += x.requestMethod + " " + x.requestURI.rawPath + " " + (x.header("x-device") ?: "-") + " " + (x.header("x-sig") != null)
            x.respond(200, """{"ok":true}""")
        }
        val r = AgentClient(listOf(base), "d42", SoftSigner()).removeSelf("d42")
        assertEquals(Unpair.REMOVED, r)
        assertEquals(listOf("POST /api/devices/d42/revoke d42 true"), seen)
        assertTrue(Forget.words(r).contains("removed from your NAS"))
    }

    @Test fun forgetSaysWhatHappenedWhenTheNasDidntRemoveIt() {
        val gone = agent { it.respond(404, """{"error":"not-found"}""") }
        assertEquals(Unpair.ALREADY_GONE, AgentClient(listOf(gone), "d1", SoftSigner()).removeSelf("d1")); server!!.stop()
        val unknown = agent { it.respond(401, """{"error":"unknown-device"}""") }
        assertEquals(Unpair.ALREADY_GONE, AgentClient(listOf(unknown), "d1", SoftSigner()).removeSelf("d1")); server!!.stop()
        val no = agent { it.respond(403, """{"error":"admin-only","message":"A phone can only remove itself."}""") }
        assertEquals(Unpair.REFUSED, AgentClient(listOf(no), "d1", SoftSigner()).removeSelf("d2"))
        val dead = ServerSocket(0).let { val p = it.localPort; it.close(); "http://127.0.0.1:$p" }
        assertEquals(Unpair.NOT_REACHED, AgentClient(listOf(dead), "d1", SoftSigner()).removeSelf("d1", timeout = 2000))
        assertEquals(Unpair.NOT_REACHED, AgentClient(emptyList(), "d1", SoftSigner()).removeSelf("d1"))
        for (u in listOf(Unpair.NOT_REACHED, Unpair.REFUSED)) assertTrue(Forget.words(u).contains("Hallow NAS on your PC"))
        assertEquals("/api/devices/d%2F..%2Fx/revoke", Forget.path("d/../x"))
    }
}
