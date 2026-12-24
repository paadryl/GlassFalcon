# Glass Falcon — Nila, plan wdrożenia kopilota i agentów

Stan bazowy: `paadryl/GlassFalcon@74c59d943c8d35c9424bd41ecf7e1ad3071f7fb5`.
Cel: Mavic 2 Zoom (wm240), Android ARM64, polska obsługa głosowa i raporty, przy zachowaniu ręcznej kontroli pilota. Testowe urządzenie docelowe: Motorola Edge 40 Neo. Nie zakładamy, że inne modele dronów, konkretny firmware lub rozpoznawanie offline są już zweryfikowane.

## 1. Audyt stanu bazowego

| Obszar | Co jest w kodzie | Wniosek |
|---|---|---|
| Połączenie | własny transport DUML w module `android/sdk`, aplikacja Android Kotlin/Compose | Zachować istniejące połączenie USB. Nie wymieniać na DJI Mobile SDK. |
| Telemetria | `Telemetry.kt`, `FlightViewModel.kt`; istnieją odczyty baterii, GPS i stanu kamery | Potrzebny adapter z czasem faktycznego odczytu każdego pola i ID sesji; brak danych nie jest zerem. |
| Kamera i radar | `VideoDecoder.kt`, `MainScreen.kt`, `CameraScreen.kt`, `RadarScreen.kt` | Nie opóźniać dekodowania obrazu ani istniejących ekranów. |
| AI | `GemmaEngine.kt`, `GemmaModelManager.kt`, tryby OFF/RULE_BASED/LOCAL w `FlightViewModel.kt` | README nie odzwierciedla aktualnych trybów. Model Gemma jest opcjonalny; istniejący kod ma ścieżkę bezpośrednio od odpowiedzi modelu do akcji. Przed integracją Nili tę ścieżkę trzeba usunąć. |
| Głos | `VoiceAnnouncer.kt` używa głosów angielskich; rozpoznawanie PTT w `FlightViewModel.kt` | PL, session ID, rozpoznawanie końcowych wyników, brak nasłuchu podczas TTS; zdolność offline do sprawdzenia na telefonie. |
| Historia | `FlightRecord.kt`, `FlightRecordsScreen.kt`, `FlightDump.kt` | Reuse istniejących zapisów. Nie przesyłać logów przez sieć bez jawnego wyboru. |
| Testy | Brak dedykowanego modułu jednostkowego kopilota w bazowym drzewie | Dodać niezależny moduł JVM; testować zanim powstanie adapter Android. |

Audyt opiera się na odczytanym drzewie i wybranych plikach. Deklaracje sprzętowe README nie są dowodem testów przeprowadzonych w ramach tej gałęzi. W szczególności zoom na Mavic 2 Zoom jest oznaczony jako niepotwierdzony.

## 2. Architektura docelowa

```mermaid
flowchart TD
    P["Pilot: PTT / tekst"] --> C["Koordynator Nila"]
    C --> V["Parser PL"]
    C --> S["Stan i diagnostyka"]
    C --> L["Analiza logów"]
    C --> G["Opcjonalny Gemma: wyjaśnienia"]
    V --> B["Bramka i potwierdzenie w UI"]
    B --> A["Adapter do istniejącej aplikacji"]
    T["Telemetria z oznaczeniem świeżości"] --> S
    T --> B
    S --> U["HUD / TTS"]
    L --> U
    G --> U
    A --> U
```

W aplikacji tylko jeden koordynator wybiera role. Parser, analiza stanu i diagnostyka są deterministyczne, nie wymagają modelu. Gemma wyjaśnia stan i odpowiada na pytania, ale jej odpowiedzi nie są poleceniami. Nie ma połączenia od modelu, obrazów, logów ani treści z sieci do wykonawcy. Agenci programistyczni (Muse Code, Codex) budują moduły poza aplikacją i nie muszą działać w telefonie.

Zakres poleceń pozostaje zamknięty: RETURN_HOME, TAKE_PHOTO, TOGGLE_RECORD, TOGGLE_LANDING_LIGHT, ZOOM_IN, ZOOM_OUT, CENTER_GIMBAL, STATUS_REPORT. Start, lądowanie, ruch, zmiana parametrów lotu i ograniczeń, modyfikacja firmware oraz geofencingu są poza zakresem Nili. Funkcje ręczne aplikacji nie są częścią tego refaktoru.

### Kontrakt działania

- **Dane:** każdy odczyt posiada źródło, ID sesji transportu, monotoniczny czas faktycznego otrzymania oraz wartość opcjonalną. Nie nadawaj nowej daty wartościom zachowanym z poprzednich pakietów lub poprzedniej sesji. Po odłączeniu nie czytaj ich jako bieżących.
- **Głos:** ręcznie rozpoczęta sesja PTT w pl-PL, końcowy ASR; nie wykonuj wyników częściowych. Brak dostępnego ASR offline oznacza czytelny komunikat i tryb tekstowy. Oddzielny kanał odczytu i TTS, priorytet dotychczasowych alarmów.
- **Bramka:** osobne sprawdzenie uprawnień, trybu, sesji, świeżości, stanu i zweryfikowanej możliwości sprzętu; w przeciwnym razie odmowa. Dla RTH i zmian stanu nagrywania/światła wymagane jawne potwierdzenie w UI z konkretnym skutkiem. Ponowna walidacja przed wysłaniem. W przypadku utraty połączenia, zmiany stanu, timeout lub zmiany trybu anuluj oczekującą akcję. Jeden głosowy zamiar -> co najwyżej jedno wywołanie. Status nie wymaga potwierdzenia.
- **Wykonanie:** bez komunikatów „wykonano” przed potwierdzeniem rzeczywistego stanu przez transport/telemetrię; niepewny wynik oznacz jako nieznany. Nie powtarzaj ryzykownych poleceń automatycznie.
- **Prywatność:** mikrofon tylko za zgodą i w aktywnej sesji, transkrypcja i logi lokalnie, brak kluczy w repozytorium i APK. Gemma może być pobrana przed lotem; brak modelu nie blokuje parsera, raportów i alarmów.
- **Niezależność:** zero blokowania wątku transportu/obrazu obliczeniami modelu; przy braku RAM, sieci, przeciążeniu lub wyłączeniu AI podstawowy HUD i ręczne sterowanie mają działać.

W pierwszej wersji modułu `android/copilot` nie ma wykonawcy ani połączenia z dronem. Zamiary są wyłącznie podglądem, a raporty działają na przekazanych migawkach. Domyślne 3000 ms do testowania świeżości nie jest zweryfikowaną normą dla wszystkich danych; w adapterze należy ustalić TTL per typ odczytu.

## 3. Roadmapa i bramki wydania

| Etap | Zakres | Kryterium odbioru | Stan |
|---|---|---|---|
| GF-01 | Parser PL, analityk stanu, diagnostyka, podsumowanie zapisów, koordynator podglądu | Testy JVM: frazy pozytywne, negacje, nieznane wartości, poprzednie sesje, symulacja, propozycje bez wykonania | Kod modułu gotowy; testy jednostkowe uruchomione. |
| GF-02 | Integracja tylko do odczytu: adapter telemetrii z SDK, tryb „Nila PL”, odpowiedź tekstowa i PTT/TTS | APK debug buduje się; testy na symulatorze/przechwyconych danych i na Motoroli z dronem na ziemi. „Nila, jaki stan?” odczytuje realną baterię lub brak danych. | Kod integracji GF-02 i 494 testy JVM gotowe; kompilacja pełnej APK i test sprzętowy są odrębnymi bramkami (patrz GF02.md). |
| GF-03 | Bezpieczna integracja komend: preview, bramka, potwierdzenie, osobny wykonawca | Test z transportem fake: odrzucenie starych sesji, timeoutów, wielokrotnych wywołań, braku gotowości. Żadna odpowiedź Gemmy/vision nie dochodzi do wykonawcy. | Do wykonania |
| GF-04 | Komendy kamerowe, zoom, gimbal, światło — pojedynczo | Test stanowiskowy ze zdjętymi śmigłami na wm240; odpowiedź potwierdzona z urządzenia. Funkcję niepotwierdzoną zostaw wyłączoną. RTH odrębnie w kontrolowanej procedurze, bez automatycznych prób lotu na etapie testów stołowych. | Do wykonania |
| GF-05 | Analiza logów i materiały, polskie alarmy, ergonomia HUD | Brak fałszywych danych, czytelne oznaczenia źródeł i czasu, prawidłowe działanie offline. | Do wykonania |
| GF-06 | Opcjonalne wyjaśnienia Gemma, pomiary RAM/CPU i stabilności, regresja | Model nie jest bramką dostępu do raportu ani sterowania ręcznego. Brak modelu / crash modelu nie wyłącza HUD. Kandydat APK po pełnej weryfikacji. | Do wykonania |

### Ekrany docelowe

- HUD: bateria, wysokość względna, prędkość, odległość od HOME, GPS, połączenie i sygnały ostrzegawcze nad obrazem. Kopilot ma przycisk PTT, ostatnią odpowiedź i znacznik „brak danych” / „symulacja”.
- Panel Nila: przycisk mów, pole tekstowe, stan mikrofonu, karta rozpoznanej komendy, jej konkretny skutek oraz ewentualne potwierdzenie/anulowanie. W trybie początkowym wyraźnie „Podgląd”; nie udawaj wykonania.
- Diagnostyka: połączenie z kontrolerem a połączenie z dronem jako osobne stany, wiek danych, stan kamery i wykryte ostrzeżenia.
- Historia: lista lotów, dane z istniejących zapisów, podsumowanie i eksport wyników z oznaczeniem brakujących danych.
- Ustawienia: polski głos offline jeśli dostępny, prywatność, tryb bez modelu, opcjonalny model i stan pamięci.

## 4. Podział prac agentów (Muse Code / Codex)

| Rola | Własność | Zadanie |
|---|---|---|
| Lead / Codex | kontrakty, dokumentacja, integracja | Odczytać repo i stan gałęzi; przydzielić po jednym niewspółdzielonym zakresie; scalać dopiero po recenzji. |
| Transport / telemetry | `android/sdk` i adapter | Zmapować potwierdzone odczyty, czasy, źródła i reset sesji. Bez nowych komend protokołu. |
| Voice / local AI | parser i adapter ASR/TTS | Locale pl-PL, sesje rozpoznawania, TTS, opt-in. Model wyłącznie wyjaśnia. |
| UI | `ui/screens` i komponenty | Podgląd, stan, dostępność, potwierdzenie, anulowanie, czytelne błędy. |
| QA | testy, raporty dowodowe | Testy JVM i fake transportu, kompilacja, regresja, dokumentacja testu sprzętowego. |

Definicje ról dla Muse Code: `docs/copilot/agents.json`. Nie wymagają konkretnego płatnego modelu. Jeśli agent nie ma dostępu do plików lub narzędzi, zgłasza blokadę. Nie deklaruje wykonania testu, którego nie uruchomił.

## 5. Proces dostarczania

1. Jedna gałąź na zadanie (np. `copilot/gf-02-readonly`), jeden właściciel zmian danego pliku. Zawsze zaczynaj od aktualnego SHA.
2. Do każdego zadania: zakres, wejście, wyjście, testy i ryzyka. Agent może pracować w osobnym worktree. Nierównoległe zmiany do `FlightViewModel.kt` integruje Lead.
3. PR do forka; najpierw draft i sprawdzenie zmian. Nie publikuj APK/release ani nie wysyłaj zmian do upstream bez decyzji właściciela.
4. Weryfikuj `cd android && ./gradlew :copilot:test`, a po integracji również `./gradlew :app:assembleDebug :app:testDebugUnitTest`. W repo obecna konfiguracja zwiększa numer wersji przy konfiguracji Gradle — nie commituj niezamierzonych zmian licznika wersji.
5. Test telefonu: osobny wpis urządzenia, wersja APK, wersja firmware, stan połączenia, rezultat, zrzut lub log bez danych wrażliwych. Testy stołowe najpierw bez śmigieł. Nie utożsamiaj symulacji z prawdziwym lotem.
6. Wydanie tylko z listą zweryfikowanych funkcji i znanych ograniczeń. Brak SDK w środowisku testowym oznacza brak pełnego testu Androida, nie „zielone” wydanie.

Plan jest decyzją projektową do wdrażania krok po kroku. GF-01 nie zmienia jeszcze istniejącej ścieżki głosowej aplikacji i nie produkuje instalacyjnego APK.
