# Runden, Tempo und Höhe · Methodenfassung 1

Stand 24.12.2026. Für die Auswertung gelten Beginn, wirksames Ende und aktive Abschnitte der Bewegung. Eine Zeitkorrektur ändert die Auswahl. Die ursprünglichen Ereignisse und Messwerte bleiben für die Rücknahme erhalten. Die Auswertung verwendet die vorhandenen Tabellen `session_event` und `location_fix`.

## Live-Bedienung

- Die Tasten **Jetzt**, **Runden** beziehungsweise **Schritte** und **Verlauf** wählen dieselben Seiten wie horizontales Wischen. Pause, Fortsetzen und Beenden sitzen unter den Seiten. Einzeln gestartete Aufzeichnungen haben eine Sicherheitsabfrage beim Beenden. Innerhalb eines Trainings führt das Beenden der Bewegung zur Trainingsliste.
- **Sperren** schützt die Live-Ansicht einschließlich der Zurück-Geste. **Entsperren** unten links und danach **Freigeben** oben rechts innerhalb von zehn Sekunden öffnen sie. Die Einstellung „Bildschirm anlassen“ im Menü ist unabhängig davon. Die Benachrichtigung und die Android-Gerätesperre bleiben eigenständig.
- Der Live-Verlauf zeigt die letzten fünf Minuten seit Öffnen des aktuellen Aufnahmeprozesses. Er behält pro Messreihe höchstens 301 Punkte. Für die Vorschau genügt der erste gültige Wert je Sekunde und ein neuer Punkt nach Signalverlust. Puls, Tempo und Luftdruck lassen sich einzeln wählen. Nach einer Fortsetzung werden frühere Runden wieder angezeigt. Der kurze Kurvenpuffer beginnt neu.
- Die Schrittseite listet auch wiederholte Schritte mit Zielzeit oder Zielstrecke und einer gegebenenfalls eingestellten Pulszone oder einem Zieltempo auf. Der aktuelle Schritt folgt dem aufgezeichneten Fortschritt des Programms.

## Manuelle Runden

Bei einer freien aktiven Aufnahme beendet **Runde** den laufenden Abschnitt und beginnt den nächsten. Der erste Tipp ist nach einer aktiven Sekunde möglich. Dieselbe Mindestzeit zwischen Marken schützt vor Doppeltipps. Während einer Pause, bei reiner Pulsmessung und während eines Intervallprogramms gibt es keine manuellen Marken.

Eine Marke ist ein Ereignis `LAP` mit Sequenznummer und Aufnahmezeit. `detail` enthält als Dezimalzahl den kumulierten Streckenzähler in Metern beim Tipp. Draußen ist das die Strecke des [Streckenfilters](distance-filter.md) abzüglich geschätzter Geraden über Empfangslücken. Drinnen gilt der fortlaufende Zähler des Trainingsgeräts. Die App teilt weder spätere Streckenkorrekturen noch geschätzte Tunnelstrecken auf einzelne Runden auf. Ein GPS-Schritt zählt, sobald der Filter ihn akzeptiert hat. Das kann bei kleinen Schritten eine Marke um wenige Meter verschieben.

Pro Runde gelten die Differenzen der aktiven Zeiten und der gemessenen Zähler. Ohne Streckenzuwachs bleibt der Wert leer. Ab 0,3 m/s ergibt sich das Tempo in Sekunden je Kilometer als aktive Millisekunden geteilt durch Meter. Der Puls ist das auf ganze Schläge gerundete arithmetische Mittel gültiger aktiver Messwerte. Für den Puls gehört der Zeitpunkt der Marke zur folgenden Runde. Nach der letzten Marke erscheint die verbleibende aktive Zeit separat. Ohne Marke entsteht keine Rundentabelle.

Beispiel mit einer Pause von Sekunde 4 bis 6 und zwei Marken bei 3 und 8 Sekunden. Die Zähler betragen 9 und 16 m. Die Runden dauern je drei aktive Sekunden und umfassen 9 und 7 m. Wird die Aufnahme auf acht Sekunden gekürzt, gibt es keinen leeren Schlussabschnitt.

## GPS-Tempo v1

Die Kurve verwendet akzeptierte GPS-Positionen in den aktiven Abschnitten. Je Position gilt das jüngste Fenster von höchstens zehn Sekunden mit mindestens zwei Positionen. Liegen für alle Werte Geschwindigkeiten vor, zählt deren arithmetisches Mittel. Sonst wird die Summe der Großkreisabstände durch die Fensterdauer geteilt. Werte unter 0,3 m/s oder über der plausiblen Höchstgeschwindigkeit der Sportart entfallen. Für die Umrechnung von m/s in s/km wird 1.000 durch die Geschwindigkeit geteilt.

Eine Pause, Unterbrechung, ein neues GPS-Teilstück oder mehr als fünf Sekunden ohne akzeptierte Position beginnen ein neues Fenster. Die Kurve verbindet keine Messlücken. Das erste Tempo nach der Lücke benötigt wieder zwei Positionen. Die Achse und die Tabelle verwenden Sekunden je Kilometer, die Punktanzeige Minuten und Sekunden je Kilometer.

## Luftdruck und Höhenprofil v1

Draußen fordert die App über Androids [Drucksensor](https://developer.android.com/reference/android/hardware/Sensor#TYPE_PRESSURE) etwa einen Wert je Sekunde an, unabhängig von GPS. Der Mindestabstand der übernommenen Messungen beträgt 900 ms. Während einer Pause eingetroffene oder vor der Fortsetzung gemessene Werte entfallen. Ende oder Abbruch des Aufnahmejobs entfernt den Listener.

- `PRESSURE_STATUS` dokumentiert die Registrierung mit `WAITING`, `ABSENT` oder `FAILED`.
- `PRESSURE_SAMPLE` trägt den eigenen monotonen Messzeitpunkt in Nanosekunden und die daraus über den Uhranker bestimmte Aufnahmezeit in Millisekunden. `detail` ist der Druck in hPa als Dezimalzahl mit Punkt. Auch gemeldete Nullen bleiben im Journal. Eine reine Nullreihe wird getrennt von einem fehlenden Sensor oder ausbleibenden Messungen ausgewiesen. Die Ursache ist daraus nicht ableitbar.
- Die Druckkurve enthält gültige aktive Messungen von 250 bis 1.100 hPa. Jeder ungültige Wert trennt die Reihe. Für die Höhe wird zuerst ein auswertbarer Druckverlauf verwendet. Fehlt er, gilt die GPS-Höhenreihe mit der längeren auswertbaren Zeit, bei Gleichstand die Höhe über dem mittleren Meeresspiegel. Alternativ gilt die Höhe über dem WGS84-Ellipsoid. Beide Bezugssysteme bleiben getrennt. GPS-Höhen stammen aus den akzeptierten Positionen. Ihre vertikale Genauigkeit ist nicht gesondert gewichtet.

1. Jedes zusammenhängende Stück wird einzeln ausgewertet. Pausen, Unterbrechungen, fehlende Höhen, ungültige Werte und Zeitabstände über fünf Sekunden trennen die Stücke.
2. Der Median aus Vorgänger, aktuellem Wert und Nachfolger unterdrückt Einzelspitzen. Die beiden Randpunkte entfallen. Ein Höhenunterschied erfordert mindestens zwei benachbarte Medianwerte, also vier zusammenhängende Messungen.
3. Druckhöhen verwenden die Näherung aus [SensorManager.getAltitude](https://developer.android.com/reference/android/hardware/SensorManager#getAltitude(float,float)). Für den Druck p und den ersten gefilterten Druck p₀ desselben Stücks gilt in Metern `44330 × (1 − (p / p₀)^(1 / 5.255))`. Jedes Stück beginnt bei 0 m. Wetterwechsel und Luftströmungen können den Druck verändern. Das Ergebnis beschreibt relative Änderungen. GPS-Werte behalten ihren jeweiligen Höhenbezug.
4. Die Schwelle beträgt 3 m bei Druck und 10 m bei GPS. Ein Sprung von mehr als dieser Schwelle plus 5 m je verstrichener Sekunde trennt das Stück. Der Sprung selbst trägt weder zum Anstieg noch zum Abstieg bei.
5. Die erste Änderung ab der Schwelle zählt vollständig. In dieselbe Richtung zählen weitere Extremwerte sofort. Eine Umkehr wird erst gezählt, wenn der Abstand vom erreichten Extremwert die Schwelle erreicht. Damit werden kleine Gegenbewegungen übersprungen. Über Teilstückgrenzen hinweg wird nichts addiert. Die Abdeckung summiert nur die Zeit zwischen tatsächlich verbundenen Punkten.

Eine konstante gültige Reihe kann 0 m Anstieg und Abstieg ergeben. Ohne auswertbaren Abschnitt bleiben beide Werte unbekannt. Flache Wellen unter der Schwelle können verloren gehen. Rauschen und Wetteränderungen können falsche Höhenmeter erzeugen. Das Verfahren ist eine Schätzung ohne Geländemodell.

Beispiel bei sekündlicher Folge der Druckwerte 1000, 1000, 999,5, 999, 999, 999,5, 1000 und 1000 hPa. Das Profil steigt um etwa 8,44 m und fällt anschließend um denselben Betrag. Eine folgende Null und vier Werte von 990 hPa beginnen ein neues Stück bei relativer Höhe null und tragen keinen weiteren Anstieg bei.

## Tabellen und Prüfung

Die gewählte Kurve öffnet die Tabelle und den [CSV-Export](../formats/table-csv.md) mit denselben Punkten. `elapsed` zählt Millisekunden seit Aufnahmestart, `gap_before` kennzeichnet den ersten Wert jedes Stücks. Die Drucktabelle bietet zusätzlich die Rohwerte einschließlich Nullen und den ursprünglichen Messzeitpunkt in Nanosekunden seit Gerätestart. Die Rundentabelle enthält Nummer, aktive Millisekunden, Meter, Sekunden je Kilometer und mittleren Puls. Die Schlussstrecke hat keine Nummer.

Implementierung im App-Modul unter [RunAnalysis](../../app/src/main/kotlin/malteish/athlete/recording/RunAnalysis.kt), [RunLaps](../../app/src/main/kotlin/malteish/athlete/recording/RunLaps.kt) und [PhonePressure](../../app/src/main/kotlin/malteish/athlete/recording/PhonePressure.kt). Synthetische Fälle stehen in [RunAnalysisTest](../../app/src/test/kotlin/malteish/athlete/recording/RunAnalysisTest.kt) und [RunValuesTest](../../app/src/test/kotlin/malteish/athlete/ui/RunValuesTest.kt).

Am Gerät separat prüfen lassen sich lange Aufnahmen mit ausgeschaltetem Display, große Schrift, die zweistufige Sperre, Pausen, Sensorabschaltung, reine Nullreihen und Fortsetzung nach Prozessverlust. Die synthetischen Fälle belegen keine Messgenauigkeit auf einer realen Strecke.
