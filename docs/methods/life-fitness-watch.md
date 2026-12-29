# Life Fitness · Was die Uhrenkopplung für Athlete bringt

**Für Stufentests bleibt die direkte Bluetooth-Verbindung zum Laufband der sinnvollste Weg.** Das Anhalten der Uhr am NFC-Feld startet die Kopplung. In den öffentlichen Herstellerunterlagen ist kein Verfahren beschrieben, mit dem eine eigenständige Android-App über diese Uhrenkopplung laufend Tempo und Steigung abrufen kann.

## Welche Daten fließen wohin?

- **Apple Watch mit GymKit.** Das Band liefert Tempo und Strecke. Die Uhr misst den Puls und berechnet den Kalorienverbrauch. Beide Seiten gleichen Trainingsdaten ab. Wer sich zusätzlich an der Konsole anmeldet, muss damit rechnen, dass der Betreiber des Herstellerdienstes synchronisierte Daten speichert. [Life Fitness zu GymKit](https://www.lifefitness.com/en-us/customer-support/education-hub/blog/treadmill-console-buyers-guide) und [Apple zum Datenaustausch](https://www.apple.com/uk/legal/privacy/data/en/gymkit/).
- **Samsung Galaxy Watch.** Für die Discover SE3 HD mit Software 4.13 beschreibt Life Fitness die Übertragung des Live-Pulses von der Uhr ans Gerät. Nach dem Training erscheint auf der Uhr eine Zusammenfassung mit Dauer, Puls und Kalorien. Welche Messwerte die Konsole während des Laufs an die Uhr schickt, lässt diese Beschreibung offen. [Life Fitness zur Galaxy Watch und SE3 HD](https://support.lifefitness.com/hc/en-us/articles/360044565874--Life-Fitness-Discover-SE3HD-Cybex-70T-Samsung-Galaxy-Watch-Compatibility).

Die beiden Logos auf dem Touchscreen lassen das genaue Modell und die Firmware offen. Auch die [Discover SE4](https://support.lifefitness.com/hc/en-us/articles/10249158664983-Life-Fitness-Discover-SE4-Console) unterstützt beide Uhren. Dass eine Konsole Steigung anzeigt, belegt noch keine Übertragung an die Uhr.

## Was Athlete auswerten kann

[Samsung dokumentiert für Samsung Health](https://developer.samsung.com/health/accessory/accessory-faq.html) auch den direkten Empfang von Laufbanddaten wie aktueller Geschwindigkeit und Strecke per Bluetooth Low Energy und Fitness Machine Service (FTMS). Athlete kann diesen Bluetooth-Standard selbst nutzen. Dazu braucht es weder eine Uhr noch Samsung Health.

Entscheidend sind tatsächlich empfangene Meldungen von **Treadmill Data** (`0x2ACD` im Dienst `0x1826`). Die Steigung ist laut [Bluetooth SIG, FTMS ICS, Tabelle 5](https://files.bluetooth.com/wp-content/uploads/dlm_uploads/2024/10/FTMS.ICS.p5.pdf#page=9) optional. Bleibt der Messwertzähler bei null, fehlt der Nachweis eines Datenstroms. Kommt nur Tempo an, bleibt die Steigung unbekannt. Für die [Laufbanddiagnose in Athlete](life-fitness.md) ist deshalb keine zusätzliche Watch-Kopplung vorgesehen.
