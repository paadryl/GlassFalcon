// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class LiveTelemetryTest {
    private val t = LiveTelemetry()
    private fun osd(size: Int = 42, battery: Int = 72, sats: Int = 14): ByteArray =
        ByteArray(size).also { p ->
            if (size >= 30) ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(16, 125); putShort(18, 30); putShort(20, 40); putShort(22, 0)
            }
            if (size > 40) p[40] = battery.toByte()
            if (size > 36) p[36] = sats.toByte()
        }
    private fun receive(epoch: Long, at: Long, p: ByteArray = osd()) = t.accept(epoch, at, 3, 0x43, p)
    private fun snapshot(epoch: Long = 1, now: Long = 1000, connected: Boolean = true, sim: Boolean = false) =
        t.snapshot(epoch, now, connected, sim)

    @Test fun genuineFieldsOnly() {
        receive(1, 1000)
        val s = snapshot()
        assertTrue(s.connected)
        assertEquals(72, s.batteryPercent?.value)
        assertEquals(12.5, s.relativeAltitudeM?.value)
        assertEquals(5.0, s.speedMps?.value)
        assertEquals(14, s.gpsSatellites?.value)
        assertNull(s.distanceToHomeM)
        assertNull(s.warnings)
    }
    @Test fun missingFieldsDoNotBecomeZero() {
        receive(1, 1000, osd(30))
        val s = snapshot()
        assertTrue(s.connected)
        assertNull(s.batteryPercent)
        assertNull(s.gpsSatellites)
    }
    @Test fun invalidPercentageAndGpsAreNotReported() {
        receive(1, 1000, osd(battery = 0, sats = 255))
        val s = snapshot()
        assertNull(s.batteryPercent)
        assertNull(s.gpsSatellites)
    }
    @Test fun zeroBatteryDoesNotRestampPreviousReading() {
        receive(1, 1000)
        receive(1, 3000, osd(battery = 0))
        receive(1, 4001, osd(battery = 0))
        assertEquals(1000L, snapshot(now = 4001).batteryPercent?.receivedAtMs)
        assertTrue(FlightStatusAgent().report(snapshot(now = 4001), 4001).text.contains("Bateria: brak danych"))
    }
    @Test fun transportWithoutFreshAircraftIsNotLinked() {
        assertFalse(snapshot().connected)
        receive(1, 1000, osd(20))
        assertFalse(snapshot().connected)
        receive(1, 1000)
        assertFalse(snapshot(now = 4001).connected)
        assertFalse(snapshot(connected = false).connected)
    }
    @Test fun simulationNeverReturnsLiveValues() {
        receive(1, 1000)
        val s = snapshot(sim = true)
        assertEquals(DataSource.SIMULATION, s.source)
        assertFalse(s.connected)
        assertNull(s.batteryPercent)
    }
    @Test fun reconnectAndLateFrames() {
        receive(1, 1000)
        assertFalse(snapshot(epoch = 2).connected)
        receive(2, 2000, osd(30))
        receive(1, 2100)
        val s = snapshot(epoch = 2, now = 2200)
        assertTrue(s.connected)
        assertNull(s.batteryPercent)
        assertNull(s.gpsSatellites)
    }
    @Test fun recoveryAfterLossCannotCarryOlderReadings() {
        receive(1, 1000)
        receive(1, 5000, osd(30))
        assertNull(snapshot(now = 5000).batteryPercent)
    }
    @Test fun smartBatteryNeedsFreshOsd() {
        val p = ByteArray(21).also { it[20] = 62 }
        t.accept(1, 999, 13, 2, p)
        assertFalse(snapshot().connected)
        receive(1, 1000, osd(30))
        t.accept(1, 1001, 13, 2, p)
        assertEquals(62, snapshot(now = 1001).batteryPercent?.value)
        t.accept(1, 1002, 13, 2, p.also { it[20] = 0 })
        assertNull(snapshot(now = 1002).batteryPercent)
    }
    @Test fun linkDiagnosticsDistinguishTransportAircraftAndTelemetryAge() {
        assertEquals(LinkObservation(LinkState.WAITING_FOR_OSD), snapshot().link)
        assertEquals(LinkObservation(LinkState.TRANSPORT_CLOSED), snapshot(connected = false).link)
        assertEquals(LinkObservation(LinkState.SIMULATION), snapshot(sim = true).link)
        receive(1, 1000)
        assertEquals(LinkObservation(LinkState.LIVE_OSD, 0), snapshot().link)
        assertEquals(LinkObservation(LinkState.LIVE_OSD, 3000), snapshot(now = 4000).link)
        assertEquals(LinkObservation(LinkState.STALE_OSD, 3001), snapshot(now = 4001).link)
        assertNull(snapshot(now = 4001).batteryPercent)
        assertEquals(LinkObservation(LinkState.CLOCK_MISMATCH), snapshot(now = 999).link)
        assertEquals(LinkObservation(LinkState.WAITING_FOR_OSD), snapshot(epoch = 2).link)
    }
    @Test fun staleOsdAgeSurvivesUnrelatedFrameButNotReconnect() {
        receive(1, 1000)
        t.accept(1, 5000, 0x0d, 0x02, ByteArray(21))
        assertEquals(LinkObservation(LinkState.STALE_OSD, 4000), snapshot(now = 5000).link)
        assertEquals(LinkObservation(LinkState.WAITING_FOR_OSD), snapshot(epoch = 2, now = 5000).link)
        receive(2, 5001, osd(30))
        assertEquals(LinkObservation(LinkState.LIVE_OSD, 0), snapshot(epoch = 2, now = 5001).link)
        assertNull(snapshot(epoch = 2, now = 5001).batteryPercent)
    }
    @Test fun diagnosisShowsMissingHomeAndStaleOsdWithoutFlightReadiness() {
        receive(1, 1000)
        val agent = DiagnosticAgent()
        val live = agent.inspect(snapshot(), 1000).text
        assertTrue(live.contains("wiek: 0 ms"))
        assertTrue(live.contains("Brak aktualnego odczytu odległości od HOME"))
        assertTrue(live.contains("Brak aktualnego odczytu ostrzeżeń"))
        val stale = agent.inspect(snapshot(now = 4001), 4001).text
        assertTrue(stale.contains("odczyt OSD nieaktualny"))
        assertTrue(stale.contains("3001 ms"))
        assertFalse(stale.contains("Bateria: aktualny"))
        assertTrue(stale.contains("nie stanowi decyzji o gotowości do lotu"))
        val sim = agent.inspect(snapshot(sim = true), 1000).text
        assertTrue(sim.startsWith("SYMULACJA."))
        assertTrue(sim.contains("nie sprawdzono fizycznego drona"))
        assertFalse(sim.contains("kabel USB"))
    }
    @Test fun outOfOrderFramesCannotOverwrite() {
        receive(1, 2000)
        receive(1, 1000, osd(battery = 90))
        assertEquals(72, snapshot(now = 2000).batteryPercent?.value)
        assertFalse(snapshot(now = 1999).connected)
    }
}

class InputSessionTest {
    @Test fun finalIsSingleUse() {
        val s = InputSession(); val id = s.begin()
        assertTrue(s.active(id))
        assertTrue(s.finish(id))
        assertFalse(s.finish(id))
    }
    @Test fun cancellationAndReplacementRejectLateCallbacks() {
        val s = InputSession(); val first = s.begin()
        s.cancel()
        assertFalse(s.active(first))
        val second = s.begin()
        assertFalse(s.finish(first))
        val third = s.begin()
        assertFalse(s.finish(second))
        assertTrue(s.finish(third))
    }
}
