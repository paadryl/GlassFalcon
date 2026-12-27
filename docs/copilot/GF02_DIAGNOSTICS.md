# GF-02.1 — diagnostyka odbioru telemetrii

Rozbudowa etapu GF-02 przed testem sprzętowym (bez przechodzenia do GF-03). Bazą jest `26d243eab316ec279d9db443c129a79621f7aa73` z draft PR #1.

## Nowość
W trybie Nila PL polecenie „diagnostyka” lub „sprawdź połączenie” rozróżnia symulację, brak aktywnego transportu, oczekiwanie na pierwszy OSD w bieżącej sesji, przestarzały OSD, nieprawidłowy czas odczytu i bieżący OSD. Wiek jest liczony w ms z tego samego zegara monotonicznego. Przez zmianę sesji nie przenosimy poprzedniego wieku. Brak danych nie jest zerem. Raport pokazuje także brak wysokości względnej, prędkości, HOME oraz ostrzeżeń. Brak ostrzeżeń w odebranym odczycie nie oznacza gotowości do lotu.

Nie zmienia się protokół transportu, konfiguracja drona, funkcje lotu ani wykonanie komend Nili. Wszystkie polecenia zmiany stanu nadal są wyłącznie podglądem. Nie zastępujemy własnego transportu przez DJI MSDK. Próg 3000 ms pozostaje roboczy.

## Testy
Dodano 3 testy regresji JVM: stany i granica TTL, utrata strumienia z ruchem innych ramek i reconnect, raport brakujących pól i symulacji. Uruchom z katalogu android:

```bash
bash gradlew :copilot:test :app:assembleDebug -PpublicRelease=true
```

Wymagane narzędzia: Java 17, Android SDK 34, dostęp do zależności Gradle. Wynik należy odczytać z faktycznego wykonania; nowe testy nie stanowią dowodu działania na dronie.

## Test na Motoroli Edge 40 Neo (na ziemi, bez śmigieł)
- Bez kontrolera: „diagnostyka” → brak aktywnego transportu.
- Po podłączeniu: oczekiwanie na OSD albo aktualny odczyt, zależnie od rzeczywistego stanu.
- Po wyłączeniu drona przy zachowanym transporcie: nieaktualny OSD lub brak potwierdzonego odczytu; brak starych wartości. Przy zamknięciu transportu: brak aktywnego transportu.
- Po ponownym połączeniu: oczekiwanie na nową telemetrię albo świeży OSD. W symulacji: wyraźne oznaczenie i brak realnych odczytów.
- Użyj podglądu „zrób zdjęcie”; nie może zostać wysłana komenda przez Nila.

GF-03 nadal zablokowany do odbioru GF-02 na fizycznym urządzeniu i udokumentowania wyniku. Nie scalać ani publikować APK bez tego odbioru.
