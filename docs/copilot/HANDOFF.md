# Handoff dla Muse / Codex

## GF-02 — bramka odbioru

Kod integracji jest na gałęzi draft PR #1. Bieżące wyniki i ograniczenia: [GF02.md](GF02.md). Pełna kompilacja przeszła, a APK debug zweryfikowano. Przed GF-03 wykonaj weryfikację Android/sprzętu. Poniżej historyczny zakres GF-02 do sprawdzenia.

Pracuj na forku `paadryl/GlassFalcon`, na gałęzi utworzonej z aktualnego stanu po przejrzeniu GF-01. Przeczytaj ROADMAP.md oraz kod i testy `android/copilot`. Nie nadpisuj prac drugiego agenta.

1. Agent telemetry: przygotuj adapter tylko do odczytu, który przekształca przychodzące dane w `FlightSnapshot`. Odczytaj rzeczywisty moment aktualizacji pola w dekoderze, unikaj reanimowania wartości zachowanych w `StateFlow` przy reconnect. Każda zmiana sesji unieważnia stary odczyt. Nie zgaduj HOME ani zera baterii, jeśli źródło nie dostarczyło wartości.
2. Agent voice: zbuduj polski tryb tekst/PTT oparty na `CopilotCoordinator`, niezależny od Gemmy. `SpeechRecognizer`: tylko finalne wyniki z bieżącej sesji, tryb offline po sprawdzeniu dostępności, wyłącz rozpoznawanie podczas TTS.
3. Agent UI: pokaż odpowiedź i podgląd zamiaru; status połączenia i czas/źródło danych. Nie dodawaj jeszcze wykonania akcji; RTH i sterowanie kamerą pozostają w istniejących ręcznych przyciskach.
4. Lead: integruj, dodaj zależność `implementation(project(":copilot"))` w app, odłącz w nowej ścieżce bezpośrednie przekazywanie odpowiedzi tekstowych/vision Gemmy do `fireCoPilotAction`. Nie mieszaj wyników z modelu z surową wypowiedzią użytkownika.
5. QA: sprawdź `./gradlew :copilot:test :app:assembleDebug :app:testDebugUnitTest`. Raport z testu JVM, testu braku połączenia i ręcznego podglądu na Androidzie. Dopiero potem test odczytu na rzeczywistym urządzeniu, bez komend lotu.

**Warunek odbioru:** APK debug na Motoroli; „Nila, jaki stan?” daje aktualne odczyty albo komunikat o ich braku. Podgląd poleceń nie wysyła ramek do drona. Żaden wynik z modelu nie może wywołać akcji. Nie przechodź do GF-03 przy błędzie.

Jeśli masz Muse Code, można uruchomić go z katalogu repozytorium z definicjami:

```bash
muse --agents "$(cat docs/copilot/agents.json)"
```

Polecenie do agenta prowadzącego:

> Zrealizuj GF-02 z docs/copilot/HANDOFF.md. Najpierw zbadaj istniejący kod i wersję bazową, potem rozdziel niezależne pliki pomiędzy telemetry, voice, ui i qa. Zsynchronizuj kontrakty przed edycją. Nie zmieniaj limitów i funkcji lotu. Zbuduj APK debug, uruchom testy i przygotuj draft PR na moim forku. Jeśli masz blokadę kompilacji lub urządzenia, odnotuj ją dokładnie.

## Współpraca

Przekazuj przez repo: link do gałęzi/PR, SHA, zmienione pliki, wynik testu, trzy najważniejsze ryzyka i kolejne zadanie. Brak dostępu do Muse Code nie blokuje pracy: role można realizować w oddzielnych sesjach agentów, korzystając z tego samego kontraktu i plików.
