// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CopilotAgentsTest {
    private val now = 15_000L
    private val id = "usb-session-2"
    private fun <T> fresh(value: T) = Reading(value, now - 100, id)
    private val live = FlightSnapshot(
        sessionId = id, connected = true, source = DataSource.LIVE,
        batteryPercent = fresh(73), relativeAltitudeM = fresh(12.5),
        speedMps = fresh(2.4), gpsSatellites = fresh(14),
        distanceToHomeM = fresh(25.0), warnings = fresh(emptyList()),
    )
    private val router = CopilotCoordinator()

    @Test fun currentStatusUsesActualValues() {
        val answer = router.submitPilotText("Nila, jaki stan?", live, now) as CopilotReply.Report
        assertTrue(answer.text.contains("73%"))
        assertTrue(answer.text.contains("12,5 m"))
        assertTrue(answer.text.contains("Satelity: 14"))
        assertTrue(answer.text.contains("HOME: 25,0 m"))
        assertFalse(answer.text.contains("SYMULACJA"))
    }

    @Test fun disconnectedStatusNeverRepeatsCachedTelemetry() {
        val answer = router.submitPilotText("podaj stan drona", live.copy(connected = false), now) as CopilotReply.Report
        assertTrue(answer.text.contains("Brak połączenia"))
        assertFalse(answer.text.contains("73%"))
    }

    @Test fun timestampFromPreviousConnectionIsNotLiveData() {
        val answer = router.submitPilotText("podaj stan drona", live.copy(sessionId = "usb-session-3"), now) as CopilotReply.Report
        assertEquals("Brak aktualnych danych telemetrycznych.", answer.text)
    }

    @Test fun staleFutureInvalidAndMissingFieldsDoNotAppearAsFacts() {
        val partial = live.copy(
            batteryPercent = Reading(73, now - 3001, id),
            relativeAltitudeM = Reading(90.0, now + 1, id),
            speedMps = fresh(Double.NaN),
            gpsSatellites = fresh(-1),
            distanceToHomeM = null,
            warnings = fresh(listOf("Test warning"))
        )
        val text = FlightStatusAgent().report(partial, now).text
        assertFalse(text.contains("73%"))
        assertFalse(text.contains("90,0"))
        assertFalse(text.contains("NaN"))
        assertFalse(text.contains("Satelity: -1"))
        assertTrue(text.contains("Bateria: brak danych"))
        assertTrue(text.contains("Test warning"))
    }

    @Test fun zeroIsARealReadingWhenExplicitlySupplied() {
        val text = FlightStatusAgent().report(live.copy(batteryPercent = fresh(0), distanceToHomeM = fresh(0.0)), now).text
        assertTrue(text.contains("Bateria: 0%"))
        assertTrue(text.contains("HOME: 0,0 m"))
    }

    @Test fun simulationAlwaysLabelled() {
        val sim = live.copy(source = DataSource.SIMULATION)
        assertTrue((router.submitPilotText("jaki stan?", sim, now) as CopilotReply.Report).text.startsWith("SYMULACJA."))
        assertTrue((router.submitPilotText("diagnostyka", sim, now) as CopilotReply.Diagnosis).text.startsWith("SYMULACJA."))
        assertTrue((router.submitPilotText("zrób zdjęcie", sim, now) as CopilotReply.Preview).text.startsWith("SYMULACJA."))
    }

    @Test fun writeActionsAreOnlyPreviews() {
        val commands = mapOf(
            "wróć do domu" to DroneAction.RETURN_HOME,
            "zrób zdjęcie" to DroneAction.TAKE_PHOTO,
            "przełącz nagrywanie" to DroneAction.TOGGLE_RECORD,
            "przełącz dolne światło" to DroneAction.TOGGLE_LANDING_LIGHT,
            "przybliż obraz" to DroneAction.ZOOM_IN,
            "oddal obraz" to DroneAction.ZOOM_OUT,
            "wycentruj gimbal" to DroneAction.CENTER_GIMBAL
        )
        for ((phrase, expected) in commands) {
            val reply = router.submitPilotText(phrase, live, now) as CopilotReply.Preview
            assertEquals(expected, reply.action)
            assertEquals(expected in setOf(DroneAction.RETURN_HOME, DroneAction.TOGGLE_RECORD, DroneAction.TOGGLE_LANDING_LIGHT), reply.requiresConfirmation)
            assertTrue(reply.text.contains("nie wysłano"))
        }
    }

    @Test fun modelLikeOutputsAndUnauthorizedSpeechAreNotActions() {
        for (text in listOf("ACTION: RETURN_HOME", "wyląduj", "startuj", "tak", "potwierdzam powrót do domu", "nie wracaj do domu")) {
            assertInstanceOf(CopilotReply.Unrecognized::class.java, router.submitPilotText(text, live, now))
        }
    }

    @Test fun diagnosisDoesNotDeclareReadyForFlight() {
        val report = DiagnosticAgent().inspect(live, now).text
        assertTrue(report.contains("nie stanowi decyzji o gotowości do lotu"))
        assertTrue(DiagnosticAgent().inspect(live.copy(warnings = null), now).text.contains("Brak aktualnego odczytu ostrzeżeń"))
    }

    @Test fun logSummaryCountsOnlyValidReadings() {
        val summary = FlightLogAgent().summarize(listOf(
            LogSample(90, 0.0), LogSample(42, 30.0), LogSample(-1, Double.NaN), LogSample(null, null)
        ))
        assertEquals(FlightLogSummary(4, 2, 42, 2, 30.0), summary)
        assertEquals(FlightLogSummary(0, 0, null, 0, null), FlightLogAgent().summarize(emptyList()))
    }
}
