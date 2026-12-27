// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Read-only adapter for the existing Mavic 2 OSD decoder layout. The caller must validate
 * frame integrity and origin before submitting. No cached HUD values, simulator or TX handles.
 */
class LiveTelemetry(private val maxAgeMs: Long = 3_000) {
    init { require(maxAgeMs > 0) }
    private var generation = -1L
    private var osdAt: Long? = null
    // Remember only the most recent validated OSD timestamp in this connection for diagnostics.
    private var lastOsdAt: Long? = null
    private var battery: Reading<Int>? = null
    private var altitude: Reading<Double>? = null
    private var speed: Reading<Double>? = null
    private var satellites: Reading<Int>? = null
    private var lastAt = -1L
    private fun session() = "rx-$generation"
    private fun clear() { osdAt = null; battery = null; altitude = null; speed = null; satellites = null }
    private fun fresh(at: Long?, now: Long) = at != null && now >= at && now - at <= maxAgeMs
    private fun <T> reading(value: T, now: Long) = Reading(value, now, session())

    @Synchronized
    fun accept(epoch: Long, now: Long, cmdSet: Int, cmdId: Int, payload: ByteArray) {
        if (epoch < 0 || epoch < generation || now < 0) return
        if (epoch != generation) { clear(); generation = epoch; lastAt = -1; lastOsdAt = null }
        if (now < lastAt) return
        lastAt = now
        // Never carry readings through loss of the aircraft stream, even on the same USB link.
        if (!fresh(osdAt, now)) clear()
        when {
            cmdSet == 0x03 && cmdId == 0x43 && payload.size >= 30 -> {
                osdAt = now
                lastOsdAt = now
                val bb = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
                altitude = reading(bb.getShort(16) * 0.1, now)
                val vx = bb.getShort(18) * 0.1
                val vy = bb.getShort(20) * 0.1
                val vz = bb.getShort(22) * 0.1
                speed = sqrt(vx * vx + vy * vy + vz * vz).takeIf { it < 200 }?.let { reading(it, now) }
                satellites = payload.getOrNull(36)?.toInt()?.and(0xff)?.takeIf { it in 0..40 }?.let { reading(it, now) }
                // OSD 0 is an unsynchronised battery, never a freshly measured 0%.
                payload.getOrNull(40)?.toInt()?.and(0xff)?.takeIf { it in 1..100 }?.let { battery = reading(it, now) }
            }
            cmdSet == 0x0d && cmdId == 0x02 && payload.size > 20 && fresh(osdAt, now) -> {
                battery = (payload[20].toInt() and 0xff).takeIf { it in 1..100 }?.let { reading(it, now) }
            }
        }
    }

    @Synchronized
    fun snapshot(epoch: Long, now: Long, transportConnected: Boolean, simulation: Boolean): FlightSnapshot {
        if (simulation) return FlightSnapshot("simulation", false, DataSource.SIMULATION,
            link = LinkObservation(LinkState.SIMULATION))
        fun unavailable(state: LinkState, age: Long? = null) =
            FlightSnapshot("rx-$epoch", false, DataSource.LIVE, link = LinkObservation(state, age))
        if (!transportConnected) return unavailable(LinkState.TRANSPORT_CLOSED)
        if (now < 0) return unavailable(LinkState.CLOCK_MISMATCH)
        if (epoch != generation) return unavailable(LinkState.WAITING_FOR_OSD)
        val last = lastOsdAt ?: return unavailable(LinkState.WAITING_FOR_OSD)
        if (now < last || now < lastAt) return unavailable(LinkState.CLOCK_MISMATCH)
        val age = now - last
        if (!fresh(osdAt, now)) return unavailable(LinkState.STALE_OSD, age)
        // HOME and complete warning coverage have not been verified. Leave them unavailable.
        return FlightSnapshot(session(), true, DataSource.LIVE,
            batteryPercent = battery, relativeAltitudeM = altitude, speedMps = speed, gpsSatellites = satellites,
            link = LinkObservation(LinkState.LIVE_OSD, age))
    }
}
