# Glass Falcon Copilot — GF-01

Niezależny moduł Kotlin/JVM: 66 wariantów ośmiu polskich zamiarów, raport aktualnej telemetrii, diagnostyka odczytów, podsumowanie próbek z historii oraz koordynator podglądu.

Moduł nie ma dostępu do transportu, Androida, modelu AI ani sieci. Nie jest samodzielnym APK. Na wejściu wymaga zweryfikowanych odczytów. Wartość null oznacza brak danych, symulacja zawsze jest oznaczona. Kontrola świeżości nie dowodzi prawidłowości danych; adapter do rzeczywistego sprzętu jest następnym etapem.

Testy (JDK 17 i konfiguracja Android SDK potrzebna do konfiguracji głównego projektu Gradle):

```bash
cd android
./gradlew :copilot:test
```

Kolejne etapy: `../../docs/copilot/ROADMAP.md`, `../../docs/copilot/HANDOFF.md`.

Weryfikacja GF-01: 482/482 testów JUnit Jupiter przeszły po kompilacji samodzielnych źródeł kompilatorem Kotlin 2.2.21 (docelowy bytecode JVM 17). Nie uruchomiono pełnej konfiguracji Gradle/Android SDK ani testów telefonu lub drona.
