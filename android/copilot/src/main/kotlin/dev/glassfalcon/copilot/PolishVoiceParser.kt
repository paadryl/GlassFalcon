// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.copilot

import java.text.Normalizer
import java.util.Locale

enum class DroneAction {
    RETURN_HOME,
    TAKE_PHOTO,
    TOGGLE_RECORD,
    TOGGLE_LANDING_LIGHT,
    ZOOM_IN,
    ZOOM_OUT,
    CENTER_GIMBAL,
    STATUS_REPORT
}

private const val MAX_INPUT_LENGTH = 160
private val COMBINING_MARKS = Regex("\\p{M}+")
private val PUNCTUATION = Regex("\\p{P}+")
private val SPACES = Regex("[\\s\\p{Z}]+")

/** Normalizacja tekstu; sama ta funkcja NIE sprawdza bezpieczeństwa komendy. */
fun normalizePolishCommand(text: String): String {
    val lower = text.lowercase(Locale.ROOT).replace('ł', 'l')
    return Normalizer.normalize(lower, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .replace(PUNCTUATION, " ")
        .replace(SPACES, " ")
        .trim()
}

private val COMMANDS: Map<String, DroneAction> = buildMap {
    fun register(action: DroneAction, vararg variants: String) {
        for (variant in variants) {
            val key = normalizePolishCommand(variant)
            require(key.isNotEmpty()) { "Pusty alias komendy" }
            require(put(key, action) == null) { "Powtórzony alias: $key" }
        }
    }

    register(DroneAction.RETURN_HOME,
        "wróć do domu",
        "wracaj do domu",
        "powróć do domu",
        "wróć do punktu home",
        "rozpocznij powrót do domu",
        "uruchom powrót do domu",
        "wróć do zapisanego punktu home",
        "proszę wróć do domu"
    )
    register(DroneAction.TAKE_PHOTO,
        "zrób zdjęcie",
        "wykonaj zdjęcie",
        "zrób fotografię",
        "wykonaj fotografię",
        "zrób fotkę",
        "zrób zdjęcie teraz",
        "zrób jedno zdjęcie",
        "proszę zrób zdjęcie"
    )
    register(DroneAction.TOGGLE_RECORD,
        "przełącz nagrywanie",
        "przełącz nagrywanie wideo",
        "przełącz nagrywanie video",
        "przełącz nagrywanie filmu",
        "przełącz nagrywanie kamery",
        "zmień stan nagrywania",
        "przełącz rejestrowanie filmu",
        "proszę przełącz nagrywanie"
    )
    register(DroneAction.TOGGLE_LANDING_LIGHT,
        "przełącz światło do lądowania",
        "przełącz światła do lądowania",
        "przełącz dolne światło",
        "przełącz dolne oświetlenie",
        "zmień stan światła do lądowania",
        "przełącz oświetlenie do lądowania",
        "przełącz dolną lampę",
        "proszę przełącz światło do lądowania"
    )
    register(DroneAction.ZOOM_IN,
        "przybliż obraz",
        "powiększ obraz",
        "zwiększ zoom",
        "zwiększ zum",
        "zbliż obraz",
        "ustaw większy zoom",
        "przybliż widok",
        "przybliż obraz o krok",
        "proszę przybliż obraz"
    )
    register(DroneAction.ZOOM_OUT,
        "oddal obraz",
        "pomniejsz obraz",
        "zmniejsz zoom",
        "zmniejsz zum",
        "oddal widok",
        "ustaw mniejszy zoom",
        "poszerz kadr",
        "oddal obraz o krok",
        "proszę oddal obraz"
    )
    register(DroneAction.CENTER_GIMBAL,
        "wycentruj gimbal",
        "wyśrodkuj gimbal",
        "ustaw gimbal na wprost",
        "skieruj kamerę na wprost",
        "ustaw kamerę na wprost",
        "wycentruj gim bal",
        "wycentruj gimbala",
        "proszę wycentruj gimbal"
    )
    register(DroneAction.STATUS_REPORT,
        "podaj status drona",
        "podaj stan drona",
        "raport o stanie drona",
        "odczytaj status lotu",
        "podaj raport lotu",
        "sprawdź stan drona",
        "odczytaj stan drona",
        "proszę podaj status drona"
    )
}.toMap()

private fun isSpace(c: Char): Boolean =
    c == ' ' || c == '\t' || c == '\n' || c == '\r' || Character.isSpaceChar(c)

private fun isAllowedCharacter(c: Char): Boolean {
    val type = Character.getType(c)
    return c.isLetter() || isSpace(c) ||
        type == Character.NON_SPACING_MARK.toInt() ||
        type == Character.COMBINING_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt() ||
        c == ',' || c == '.' || c == '!' || c == '…'
}

/**
 * Rozpoznaje wyłącznie całe komendy z listy. Zwrócona akcja to zamiar,
 * który nadal wymaga kontroli stanu drona i ewentualnego potwierdzenia.
 * Zawsze przekazuj oryginalny, końcowy tekst ASR, bez wstępnej normalizacji.
 */
fun parsePolishCommand(text: String): DroneAction? {
    if (text.isEmpty() || text.length > MAX_INPUT_LENGTH) return null
    // Odrzuca m.in. ?, cudzysłowy, cyfry, emoji i znaki niewidoczne.
    if (text.any { !isAllowedCharacter(it) }) return null

    var body = text.trim(::isSpace)
    // Dopuszczamy kropki, wykrzykniki i wielokropek tylko na końcu.
    body = body.trimEnd { it == '.' || it == '!' || it == '…' }
        .trimEnd(::isSpace)
    if (body.any { it == '.' || it == '!' || it == '…' }) return null

    return COMMANDS[normalizePolishCommand(body)]
}
