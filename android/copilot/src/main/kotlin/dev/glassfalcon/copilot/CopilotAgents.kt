// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

import java.util.Locale

/** Every reading belongs to one connection and uses the same monotonic clock as nowMs. */
data class Reading<T>(val value: T, val receivedAtMs: Long, val sessionId: String)

enum class DataSource { LIVE, SIMULATION }

/** Observed transport/aircraft telemetry status, not a flight-readiness decision. */
enum class LinkState { SIMULATION, TRANSPORT_CLOSED, WAITING_FOR_OSD, STALE_OSD, CLOCK_MISMATCH, LIVE_OSD }
data class LinkObservation(val state: LinkState, val osdAgeMs: Long? = null)

data class FlightSnapshot(
    val sessionId: String,
    val connected: Boolean,
    val source: DataSource,
    val batteryPercent: Reading<Int>? = null,
    val relativeAltitudeM: Reading<Double>? = null,
    val speedMps: Reading<Double>? = null,
    val gpsSatellites: Reading<Int>? = null,
    val distanceToHomeM: Reading<Double>? = null,
    val warnings: Reading<List<String>>? = null,
    val link: LinkObservation? = null,
) {
    init { require(sessionId.isNotBlank()) }
}

/** No hardware handles, I/O, network, or Android dependency. A result is display data only. */
sealed interface CopilotReply {
    data class Report(val text: String) : CopilotReply
    data class Diagnosis(val text: String) : CopilotReply
    data class Preview(val action: DroneAction, val requiresConfirmation: Boolean, val text: String) : CopilotReply
    data class Unrecognized(val text: String = "Nie rozpoznano polecenia. Spróbuj ponownie.") : CopilotReply
}

/** Provisional test thresholds; production values must be validated against each kind of telemetry. */
data class FreshnessPolicy(val maxAgeMs: Long = 3_000) {
    init { require(maxAgeMs > 0) }
    fun <T> read(snapshot: FlightSnapshot, reading: Reading<T>?, nowMs: Long): T? {
        if (!snapshot.connected || nowMs < 0 || reading == null) return null
        if (reading.sessionId != snapshot.sessionId || reading.receivedAtMs < 0 ||
            reading.receivedAtMs > nowMs || nowMs - reading.receivedAtMs > maxAgeMs) return null
        return reading.value
    }
}

private fun Double.plNumber() = String.format(Locale.forLanguageTag("pl-PL"), "%.1f", this)
private fun FlightSnapshot.label() = if (source == DataSource.SIMULATION) "SYMULACJA. " else ""

class FlightStatusAgent(private val freshness: FreshnessPolicy = FreshnessPolicy()) {
    fun report(snapshot: FlightSnapshot, nowMs: Long): CopilotReply.Report {
        val prefix = snapshot.label()
        if (!snapshot.connected) return CopilotReply.Report(prefix + "Brak połączenia z dronem. Brak aktualnych danych.")
        val battery = freshness.read(snapshot, snapshot.batteryPercent, nowMs)?.takeIf { it in 0..100 }
        val altitude = freshness.read(snapshot, snapshot.relativeAltitudeM, nowMs)?.takeIf { it.isFinite() }
        val speed = freshness.read(snapshot, snapshot.speedMps, nowMs)?.takeIf { it.isFinite() && it >= 0 }
        val satellites = freshness.read(snapshot, snapshot.gpsSatellites, nowMs)?.takeIf { it >= 0 }
        val distance = freshness.read(snapshot, snapshot.distanceToHomeM, nowMs)?.takeIf { it.isFinite() && it >= 0 }
        val warnings = freshness.read(snapshot, snapshot.warnings, nowMs)
        if (battery == null && altitude == null && speed == null && satellites == null && distance == null && warnings == null)
            return CopilotReply.Report(prefix + "Brak aktualnych danych telemetrycznych.")
        val text = listOf(
            "Bateria: " + (battery?.let { "$it%" } ?: "brak danych"),
            "Wysokość względna: " + (altitude?.let { "${it.plNumber()} m" } ?: "brak danych"),
            "Prędkość: " + (speed?.let { "${it.plNumber()} m/s" } ?: "brak danych"),
            "Satelity: " + (satellites?.toString() ?: "brak danych"),
            "Odległość od HOME: " + (distance?.let { "${it.plNumber()} m" } ?: "brak danych"),
            when {
                warnings == null -> "Ostrzeżenia: brak aktualnych danych"
                warnings.isEmpty() -> "Brak zgłoszonych ostrzeżeń"
                else -> "Zgłoszone ostrzeżenia: " + warnings.joinToString("; ")
            }
        ).joinToString(". ")
        return CopilotReply.Report(prefix + text + ".")
    }
}

class DiagnosticAgent(private val freshness: FreshnessPolicy = FreshnessPolicy()) {
    fun inspect(snapshot: FlightSnapshot, nowMs: Long): CopilotReply.Diagnosis {
        val link = snapshot.link
        val linkText = when (link?.state) {
            LinkState.SIMULATION -> "Tryb symulacji: nie sprawdzono fizycznego drona"
            LinkState.TRANSPORT_CLOSED -> "Brak aktywnego połączenia aplikacji z transportem"
            LinkState.WAITING_FOR_OSD -> "Transport otwarty, brak potwierdzonego odczytu OSD w bieżącej sesji"
            LinkState.STALE_OSD -> "Transport otwarty, odczyt OSD nieaktualny" +
                (link?.osdAgeMs?.let { " (wiek: $it ms)" } ?: "")
            LinkState.CLOCK_MISMATCH -> "Nieprawidłowy czas odczytu; dane niedostępne"
            LinkState.LIVE_OSD -> "Odebrano bieżącą telemetrię OSD" +
                (link?.osdAgeMs?.let { " (wiek: $it ms)" } ?: "")
            null -> if (snapshot.connected) "Połączenie zgłoszone przez adapter" else "Brak połączenia z dronem"
        }
        val text = buildList {
            add(linkText)
            if (!snapshot.connected) {
                add("Brak aktualnych danych telemetrycznych")
                if (snapshot.source == DataSource.LIVE)
                    add("Na ziemi sprawdź zasilanie, kabel USB i uprawnienia")
            } else {
                val battery = freshness.read(snapshot, snapshot.batteryPercent, nowMs)?.takeIf { it in 0..100 }
                val altitude = freshness.read(snapshot, snapshot.relativeAltitudeM, nowMs)?.takeIf { it.isFinite() }
                val speed = freshness.read(snapshot, snapshot.speedMps, nowMs)?.takeIf { it.isFinite() && it >= 0 }
                val gps = freshness.read(snapshot, snapshot.gpsSatellites, nowMs)?.takeIf { it >= 0 }
                val home = freshness.read(snapshot, snapshot.distanceToHomeM, nowMs)?.takeIf { it.isFinite() && it >= 0 }
                val warnings = freshness.read(snapshot, snapshot.warnings, nowMs)
                if (battery == null) add("Brak aktualnego odczytu baterii") else add("Bateria: aktualny odczyt")
                if (gps == null) add("Brak aktualnego odczytu liczby satelitów") else add("Satelity: aktualny odczyt")
                if (altitude == null) add("Brak aktualnego odczytu wysokości względnej")
                if (speed == null) add("Brak aktualnego odczytu prędkości")
                if (home == null) add("Brak aktualnego odczytu odległości od HOME")
                if (warnings == null) add("Brak aktualnego odczytu ostrzeżeń")
                else if (warnings.isNotEmpty()) add("Ostrzeżenia z telemetrii: " + warnings.joinToString("; "))
                else add("Brak zgłoszonych ostrzeżeń w otrzymanych danych")
            }
            add("Ten raport nie stanowi decyzji o gotowości do lotu")
        }.joinToString(". ") + "."
        return CopilotReply.Diagnosis(snapshot.label() + text)
    }
}

/** Offline review of samples supplied by a log adapter, never of inferred missing samples. */
data class LogSample(val batteryPercent: Int?, val relativeAltitudeM: Double?)
data class FlightLogSummary(
    val samples: Int,
    val validBatterySamples: Int,
    val minimumBatteryPercent: Int?,
    val validAltitudeSamples: Int,
    val maximumRelativeAltitudeM: Double?,
)

class FlightLogAgent {
    fun summarize(samples: List<LogSample>): FlightLogSummary {
        val batteries = samples.mapNotNull { it.batteryPercent?.takeIf { value -> value in 0..100 } }
        val altitudes = samples.mapNotNull { it.relativeAltitudeM?.takeIf(Double::isFinite) }
        return FlightLogSummary(samples.size, batteries.size, batteries.minOrNull(), altitudes.size, altitudes.maxOrNull())
    }
}

/**
 * First-stage coordinator. Only a deliberately submitted final utterance is accepted.
 * The parser recognizes proposals; this module cannot issue a flight command, even in simulation.
 * Free-form model output must never be supplied to submitPilotText.
 */
class CopilotCoordinator(
    private val status: FlightStatusAgent = FlightStatusAgent(),
    private val diagnostics: DiagnosticAgent = DiagnosticAgent(),
) {
    fun submitPilotText(finalText: String, snapshot: FlightSnapshot, nowMs: Long): CopilotReply {
        // The extra phrases are strictly read-only aliases. Keep question punctuation and wake-name
        // handling away from the action parser; never strip these from action input.
        val readOnly = finalText.trim().lowercase(Locale.ROOT)
        if (readOnly in setOf("nila, jaki stan?", "nila jaki stan", "jaki stan?", "jaki stan"))
            return status.report(snapshot, nowMs)
        if (readOnly in setOf("sprawdź połączenie", "sprawdz polaczenie", "diagnostyka"))
            return diagnostics.inspect(snapshot, nowMs)
        val action = parsePolishCommand(finalText) ?: return CopilotReply.Unrecognized()
        if (action == DroneAction.STATUS_REPORT) return status.report(snapshot, nowMs)
        val confirmation = action in setOf(DroneAction.RETURN_HOME, DroneAction.TOGGLE_RECORD, DroneAction.TOGGLE_LANDING_LIGHT)
        return CopilotReply.Preview(
            action, confirmation,
            snapshot.label() + "Rozpoznano: ${action.polishLabel()}. Tryb podglądu; nie wysłano polecenia do drona."
        )
    }
}

private fun DroneAction.polishLabel(): String = when (this) {
    DroneAction.RETURN_HOME -> "powrót do HOME"
    DroneAction.TAKE_PHOTO -> "zdjęcie"
    DroneAction.TOGGLE_RECORD -> "przełączenie nagrywania"
    DroneAction.TOGGLE_LANDING_LIGHT -> "przełączenie dolnego światła"
    DroneAction.ZOOM_IN -> "przybliżenie"
    DroneAction.ZOOM_OUT -> "oddalenie"
    DroneAction.CENTER_GIMBAL -> "wycentrowanie gimbala"
    DroneAction.STATUS_REPORT -> "stan drona"
}
