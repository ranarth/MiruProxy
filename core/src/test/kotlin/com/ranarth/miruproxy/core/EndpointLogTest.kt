package com.ranarth.miruproxy.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointLogTest {
    @Test fun endpointResolver() {
        assertEquals(Endpoint("127.0.0.1", "http://127.0.0.1:8787/v1", false), resolveEndpoint(BindMode.LOCAL, 8787, "192.168.1.5"))
        assertEquals(Endpoint("0.0.0.0", "http://192.168.1.5:9000/v1", true), resolveEndpoint(BindMode.LAN, 9000, "192.168.1.5"))
        val missing = resolveEndpoint(BindMode.LAN, 8787, null)
        assertEquals("http://localhost:8787/v1", missing.displayUrl)
        assertTrue(missing.lanIpMissing)
        assertTrue(isValidPort(1024) && isValidPort(65535))
        assertFalse(isValidPort(1023) || isValidPort(65536))
    }

    @Test fun lanIpIgnoresMobileDataAndVpn() {
        assertEquals("192.168.0.2", pickLanIp(listOf("rmnet0" to "10.1.1.1", "tun0" to "10.8.0.2", "wlan0" to "192.168.0.2")))
        assertNull(pickLanIp(listOf("rmnet0" to "10.1.1.1")))
    }

    private fun attempt(outcome: String, status: Int?, ms: Long, at: Long) =
        Attempt(model = "gemini-3.1-flash-lite", outcome = outcome, status = status, durationMs = ms, at = at)

    private val failed = LogEntry(id = "1", timestamp = 1000, durationMs = 400, slot = "a", bytes = 3167, outcome = Outcome.FAILED,
        attempts = listOf(attempt("ERR", null, 400, 1400)))
    private val retried = LogEntry(id = "2", timestamp = 1500, durationMs = 2600, slot = "a", bytes = 3167, outcome = Outcome.SUCCESS,
        model = "gemini-3.1-flash-lite", out = "7(obj)", promptTokens = 1900, completionTokens = 2200,
        attempts = listOf(attempt("OK", 200, 2600, 4100)), usage = mapOf("gemini-3.1-flash-lite" to ModelUsage(3, 181)))

    @Test fun terminalGroupsRetriesAndSummarises() {
        val text = buildTerminal(listOf(retried, failed), 60_000, english = false).joinToString("\n") { it.text }
        listOf("#1(3167) kirim...", "#1(3167) ERR 0.4s (gagal 1x)", "OK 2.6s [GEMINI-3.1-FLASH-LITE] out=7(obj) [ok:1]",
            "#1(3167) Success (2.6s, GEMINI-3.1-FLASH-LITE, out=7(obj), retry 1x)", "Total: 1/1 OK",
            "Tokens: 4.1k (in 1.9k / out 2.2k)", "Models: GEMINI-3.1-FLASH-LITE RPM=3 RPD=181",
            "Fail models: GEMINI-3.1-FLASH-LITE=1", "====[DONE]====").forEach { assertTrue("$it\n---\n$text", it in text) }
        assertEquals(1, text.split("kirim").size - 1)
    }

    @Test fun terminalStaysOpenWhileBusyAndFiltersErrors() {
        assertFalse(buildTerminal(listOf(retried), 4200, english = true).any { "[STATUS]" in it.text })
        val errors = buildTerminal(listOf(retried, failed), 60_000, english = true, errorsOnly = true)
        assertTrue(errors.any { "failed 1x" in it.text })
        assertFalse(errors.any { "Success" in it.text })
        assertTrue(buildTerminal(listOf(retried), 60_000, english = true, errorsOnly = true).isEmpty())
    }

    @Test fun usageCounterRollsOverMinuteAndDay() {
        var time = 1_000_000_000L
        val counter = UsageCounter(null) { time }
        counter.record("m")
        assertEquals(ModelUsage(1, 1), counter.snapshot()["m"])
        time += 61_000
        assertEquals(ModelUsage(0, 1), counter.snapshot()["m"])
        time += 172_800_000
        assertTrue(counter.snapshot().isEmpty())
    }
}
