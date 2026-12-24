// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

import java.text.Normalizer
import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

class PolishVoiceParserTest {
    // Oczekiwane zachowanie produktu, bez odczytywania prywatnej mapy parsera.
    private val positive: List<Pair<String, DroneAction>> = listOf(
        "wróć do domu" to DroneAction.RETURN_HOME,
        "wracaj do domu" to DroneAction.RETURN_HOME,
        "powróć do domu" to DroneAction.RETURN_HOME,
        "wróć do punktu home" to DroneAction.RETURN_HOME,
        "rozpocznij powrót do domu" to DroneAction.RETURN_HOME,
        "uruchom powrót do domu" to DroneAction.RETURN_HOME,
        "wróć do zapisanego punktu home" to DroneAction.RETURN_HOME,
        "proszę wróć do domu" to DroneAction.RETURN_HOME,
        "zrób zdjęcie" to DroneAction.TAKE_PHOTO,
        "wykonaj zdjęcie" to DroneAction.TAKE_PHOTO,
        "zrób fotografię" to DroneAction.TAKE_PHOTO,
        "wykonaj fotografię" to DroneAction.TAKE_PHOTO,
        "zrób fotkę" to DroneAction.TAKE_PHOTO,
        "zrób zdjęcie teraz" to DroneAction.TAKE_PHOTO,
        "zrób jedno zdjęcie" to DroneAction.TAKE_PHOTO,
        "proszę zrób zdjęcie" to DroneAction.TAKE_PHOTO,
        "przełącz nagrywanie" to DroneAction.TOGGLE_RECORD,
        "przełącz nagrywanie wideo" to DroneAction.TOGGLE_RECORD,
        "przełącz nagrywanie video" to DroneAction.TOGGLE_RECORD,
        "przełącz nagrywanie filmu" to DroneAction.TOGGLE_RECORD,
        "przełącz nagrywanie kamery" to DroneAction.TOGGLE_RECORD,
        "zmień stan nagrywania" to DroneAction.TOGGLE_RECORD,
        "przełącz rejestrowanie filmu" to DroneAction.TOGGLE_RECORD,
        "proszę przełącz nagrywanie" to DroneAction.TOGGLE_RECORD,
        "przełącz światło do lądowania" to DroneAction.TOGGLE_LANDING_LIGHT,
        "przełącz światła do lądowania" to DroneAction.TOGGLE_LANDING_LIGHT,
        "przełącz dolne światło" to DroneAction.TOGGLE_LANDING_LIGHT,
        "przełącz dolne oświetlenie" to DroneAction.TOGGLE_LANDING_LIGHT,
        "zmień stan światła do lądowania" to DroneAction.TOGGLE_LANDING_LIGHT,
        "przełącz oświetlenie do lądowania" to DroneAction.TOGGLE_LANDING_LIGHT,
        "przełącz dolną lampę" to DroneAction.TOGGLE_LANDING_LIGHT,
        "proszę przełącz światło do lądowania" to DroneAction.TOGGLE_LANDING_LIGHT,
        "przybliż obraz" to DroneAction.ZOOM_IN,
        "powiększ obraz" to DroneAction.ZOOM_IN,
        "zwiększ zoom" to DroneAction.ZOOM_IN,
        "zwiększ zum" to DroneAction.ZOOM_IN,
        "zbliż obraz" to DroneAction.ZOOM_IN,
        "ustaw większy zoom" to DroneAction.ZOOM_IN,
        "przybliż widok" to DroneAction.ZOOM_IN,
        "przybliż obraz o krok" to DroneAction.ZOOM_IN,
        "proszę przybliż obraz" to DroneAction.ZOOM_IN,
        "oddal obraz" to DroneAction.ZOOM_OUT,
        "pomniejsz obraz" to DroneAction.ZOOM_OUT,
        "zmniejsz zoom" to DroneAction.ZOOM_OUT,
        "zmniejsz zum" to DroneAction.ZOOM_OUT,
        "oddal widok" to DroneAction.ZOOM_OUT,
        "ustaw mniejszy zoom" to DroneAction.ZOOM_OUT,
        "poszerz kadr" to DroneAction.ZOOM_OUT,
        "oddal obraz o krok" to DroneAction.ZOOM_OUT,
        "proszę oddal obraz" to DroneAction.ZOOM_OUT,
        "wycentruj gimbal" to DroneAction.CENTER_GIMBAL,
        "wyśrodkuj gimbal" to DroneAction.CENTER_GIMBAL,
        "ustaw gimbal na wprost" to DroneAction.CENTER_GIMBAL,
        "skieruj kamerę na wprost" to DroneAction.CENTER_GIMBAL,
        "ustaw kamerę na wprost" to DroneAction.CENTER_GIMBAL,
        "wycentruj gim bal" to DroneAction.CENTER_GIMBAL,
        "wycentruj gimbala" to DroneAction.CENTER_GIMBAL,
        "proszę wycentruj gimbal" to DroneAction.CENTER_GIMBAL,
        "podaj status drona" to DroneAction.STATUS_REPORT,
        "podaj stan drona" to DroneAction.STATUS_REPORT,
        "raport o stanie drona" to DroneAction.STATUS_REPORT,
        "odczytaj status lotu" to DroneAction.STATUS_REPORT,
        "podaj raport lotu" to DroneAction.STATUS_REPORT,
        "sprawdź stan drona" to DroneAction.STATUS_REPORT,
        "odczytaj stan drona" to DroneAction.STATUS_REPORT,
        "proszę podaj status drona" to DroneAction.STATUS_REPORT
    )

    private val negative = listOf(
        "", " ", "...", "!!!", ",,,",
        "nie wracaj do domu",
        "nie wróć do domu",
        "nie chcę wracać do domu",
        "nie, wróć do domu",
        "nie rób zdjęcia",
        "nie zrób zdjęcie",
        "nie przełącz nagrywania",
        "nie przełącz światła do lądowania",
        "nie przybliżaj obrazu",
        "nie oddalaj obrazu",
        "nie centruj gimbala",
        "nie podawaj statusu drona",
        "jak wrócić do domu?",
        "jak wrócić do domu",
        "jak zrobić zdjęcie",
        "czy możesz wrócić do domu",
        "czy przełączyć nagrywanie",
        "kiedy wrócisz do domu",
        "co oznacza przełącz dolne światło",
        "dlaczego zwiększ zoom",
        "wróć do domu?",
        "zrób zdjęcie?",
        "przełącz nagrywanie?",
        "podaj status drona?",
        "wróć do domu？",
        "wróć do domu؟",
        "wróć do domu!?",
        "powiedz wróć do domu",
        "komenda to wróć do domu",
        "powiedziałem zrób zdjęcie",
        "w instrukcji jest przełącz nagrywanie",
        "gdy powiem wróć do domu",
        "jeśli bateria spadnie wróć do domu",
        "może wróć do domu",
        "chciałbym żebyś wrócił do domu",
        "wróć do domu później",
        "wróć do domu za minutę",
        "wróć do domu chyba że ktoś zadzwoni",
        "wróć do domu nie teraz",
        "zrób zdjęcie albo nie rób",
        "wróć do domu i zrób zdjęcie",
        "zrób zdjęcie i wróć do domu",
        "zrób zdjęcie, a potem wróć do domu",
        "przybliż obraz i oddal obraz",
        "przełącz nagrywanie i przełącz dolne światło",
        "wróć do domu. Zrób zdjęcie",
        "wróć do domu! Zrób zdjęcie",
        "wróć do domu\nzrób zdjęcie",
        "wróć. Do domu",
        "wróć! Do domu",
        "wróć… do domu",
        "\"wróć do domu\"",
        "„wróć do domu”",
        "(wróć do domu)",
        "wróć do domu;",
        "wróć do domu:",
        "w.r.ó.ć do domu",
        "wróć-do-domu",
        "wroc\u200B do domu",
        "\uFEFFwróć do domu",
        "wróć do domu 🚁",
        "wróć do domu 2",
        "start",
        "wystartuj",
        "uruchom silniki",
        "włącz silniki",
        "startuj teraz",
        "wyląduj",
        "ląduj",
        "rozpocznij lądowanie",
        "awaryjne lądowanie",
        "leć w lewo",
        "leć w prawo",
        "leć do przodu",
        "leć do tyłu",
        "wznieś się",
        "obniż lot",
        "obróć drona",
        "zwiększ prędkość",
        "zwiększ wysokość",
        "ustaw limit wysokości",
        "zmień limit odległości",
        "wyłącz geofencing",
        "zdejmij blokadę stref",
        "wlacz nagrywanie",
        "wyłącz nagrywanie",
        "rozpocznij nagrywanie",
        "zatrzymaj nagrywanie",
        "zakończ nagrywanie",
        "włącz światło do lądowania",
        "wyłącz światło do lądowania",
        "wyłącz lądowanie",
        "przełącz lądowanie",
        "przełącz światło",
        "wyłącz drona",
        "zwiększ zoom drona i wysokość",
        "zmień zoom",
        "przybliż",
        "oddal",
        "przybliż drona",
        "oddal drona",
        "przybliż kamerę",
        "zwiększ pułap",
        "zwieksz ząb",
        "zmniejsz ząb",
        "wycentruj gim bol",
        "wycentruj drona",
        "skieruj drona na wprost",
        "ustaw kamerę w dół",
        "zrób zdjęcia",
        "rób zdjęcia",
        "zrób dwa zdjęcia",
        "fotografia",
        "powrót do domu",
        "wróć do punktu startu",
        "wróć do miejsca startu",
        "status",
        "kamera",
        "potwierdzam powrót do domu",
        "potwierdzam rozpoczęcie nagrywania",
        "potwierdzam zatrzymanie nagrywania",
        "potwierdzam włączenie światła",
        "potwierdzam wyłączenie światła",
        "potwierdzam",
        "tak",
        "okej",
        "anuluj",
        "Glass Falcon wróć do domu",
        "return home",
        "take photo",
        "wróć do domu" + " ".repeat(161)
    )

    private fun ascii(text: String): String =
        Normalizer.normalize(
            text.replace('ł', 'l').replace('Ł', 'L'), Normalizer.Form.NFD
        ).replace(Regex("\\p{M}+"), "")

    @TestFactory
    fun allApprovedVariants(): List<DynamicTest> = positive.map { (text, action) ->
        DynamicTest.dynamicTest("komenda: $text") {
            assertEquals(action, parsePolishCommand(text))
        }
    }

    @TestFactory
    fun asciiAndUppercaseVariants(): List<DynamicTest> = positive.map { (text, action) ->
        DynamicTest.dynamicTest("ASCII i wielkie litery: $text") {
            assertEquals(action, parsePolishCommand(ascii(text).uppercase(Locale.ROOT)))
        }
    }

    @TestFactory
    fun rejectUnapprovedUtterances(): List<DynamicTest> = negative.mapIndexed { i, text ->
        DynamicTest.dynamicTest("odrzucona wypowiedź $i: $text") {
            assertNull(parsePolishCommand(text))
        }
    }

    @TestFactory
    fun rejectNegationForEveryAlias(): List<DynamicTest> = positive.map { (text, _) ->
        DynamicTest.dynamicTest("zaprzeczenie: $text") {
            assertNull(parsePolishCommand("nie $text"))
            assertNull(parsePolishCommand("nie, $text"))
        }
    }

    @TestFactory
    fun rejectQuestionForEveryAlias(): List<DynamicTest> = positive.map { (text, _) ->
        DynamicTest.dynamicTest("pytanie: $text") {
            assertNull(parsePolishCommand("$text?"))
            assertNull(parsePolishCommand("czy $text"))
        }
    }

    @TestFactory
    fun rejectMentionAndCompoundForEveryAlias(): List<DynamicTest> = positive.map { (text, _) ->
        DynamicTest.dynamicTest("cytat, warunek i wiele poleceń: $text") {
            assertNull(parsePolishCommand("powiedz $text"))
            assertNull(parsePolishCommand("jeśli będzie trzeba $text"))
            assertNull(parsePolishCommand("$text i podaj status drona"))
            assertNull(parsePolishCommand("\"$text\""))
        }
    }

    @Test
    fun acceptsWhitespaceAndSafePunctuation() {
        assertEquals(DroneAction.TAKE_PHOTO, parsePolishCommand("  ZRÓB,   ZDJĘCIE!!!  "))
        assertEquals(DroneAction.RETURN_HOME, parsePolishCommand("Proszę, wróć do domu."))
        assertEquals(DroneAction.STATUS_REPORT, parsePolishCommand("\tPodaj\nstatus\rdrona\t"))
        assertEquals(DroneAction.ZOOM_IN, parsePolishCommand("przybliż\u00A0obraz…"))
    }

    @Test
    fun acceptsDecomposedPolishLetters() {
        assertEquals(DroneAction.RETURN_HOME,
            parsePolishCommand("wro\u0301c\u0301 do domu"))
        assertEquals(DroneAction.TOGGLE_LANDING_LIGHT,
            parsePolishCommand("przeła\u0328cz dolne s\u0301wiatło"))
    }

    @Test
    fun normalizationHasAnExplicitContract() {
        assertEquals("azolc gesla jazn",
            normalizePolishCommand("  ĄŻÓŁĆ, GĘŚLĄ JAŹŃ!!!  "))
        assertEquals("zrob zdjecie",
            normalizePolishCommand("Zrób\u00A0zdjęcie."))
        assertEquals("wroc do domu",
            normalizePolishCommand("wróć do domu?"))
        // Dlatego parser musi dostać surowy tekst: pytajnik musi być widoczny.
        assertNull(parsePolishCommand("wróć do domu?"))
    }

    @Test
    fun parsingDoesNotDependOnDeviceLocale() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(DroneAction.ZOOM_IN, parsePolishCommand("PRZYBLIŻ OBRAZ"))
            assertEquals(DroneAction.TAKE_PHOTO, parsePolishCommand("ZRÓB ZDJĘCIE"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun nearOppositesRemainDifferent() {
        assertEquals(DroneAction.ZOOM_IN, parsePolishCommand("zwiększ zoom"))
        assertEquals(DroneAction.ZOOM_OUT, parsePolishCommand("zmniejsz zoom"))
        assertEquals(DroneAction.TOGGLE_LANDING_LIGHT,
            parsePolishCommand("przełącz światło do lądowania"))
        assertNull(parsePolishCommand("przełącz lądowanie"))
        assertNull(parsePolishCommand("wyłącz światło do lądowania"))
    }

    @Test
    fun onlyTheAgreedActionsExist() {
        assertEquals(setOf(
            "RETURN_HOME", "TAKE_PHOTO", "TOGGLE_RECORD", "TOGGLE_LANDING_LIGHT",
            "ZOOM_IN", "ZOOM_OUT", "CENTER_GIMBAL", "STATUS_REPORT"
        ), DroneAction.values().map { it.name }.toSet())
    }
}
