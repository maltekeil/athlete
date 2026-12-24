# Zeit- und Streckenintervalle

Ein Schritt endet nach einer vorgegebenen **Aktivzeit** oder **Strecke**. Zusätzlich kann er eine Pulszone oder ein Zieltempo in Minuten je Kilometer enthalten. Das Intensitätsziel dient zur Orientierung. Ein zu hoher Puls, ein abweichendes Tempo oder ein fehlender Pulsgurt löst keinen Wechsel aus.

## Ablauf

Im Schnelleditor, in der Vorlage und im Plan öffnet ein Tipp auf den Schritt seine Eingabe. Die Wahl **Zeit** oder **Strecke** bestimmt, welche Länge der Schritt verwendet. Bei einer Pulszone zählt die Position im für die Sportart gültigen Zonenmodell ab 1. In Modellen mit sieben Zonen entsprechen die Positionen 5, 6 und 7 den Beschriftungen 5a, 5b und 5c. Fehlt das Modell oder die eingestellte Zone, verweist die laufende Anzeige zur Einrichtung. Nach dem Schritt gilt wieder die freie Zielwahl.

Ein reines Zeitprogramm zeigt die Gesamtzeit. Bei gemischten Programmen addiert die Vorschau die Zeitabschnitte und die Streckenabschnitte jeweils für sich. Viermal 400 m Laufen mit anschließend jeweils 90 s Gehen ergibt 6:00 + 1600 m. Im Übersichtsband sind dann alle Schritte gleich breit. Das Band reiner Zeitprogramme zeigt die Länge der Schritte im Zeitmaßstab.

Während eines Streckenschritts zeigt die App verbleibende und bereits gemessene Meter. Die Taste **Schritt abschließen** verlangt eine Bestätigung. Sie ist auch bei fehlendem Signal verfügbar. Die Aufzeichnung läuft weiter, die Auswertung kennzeichnet den manuellen Wechsel und übernimmt nur gemessene Werte.

## Messung und Grenzen

- Draußen zählt der [GPS-Streckenfilter](distance-filter.md) nach Abzug der geschätzten Geraden über Empfangslücken. Drinnen gilt der fortlaufende Zähler des verbundenen Gerätes. Er verarbeitet Streckendifferenzen oder zwei aufeinanderfolgende Geschwindigkeiten und verwirft Zählersprünge, Pausen und Verbindungswechsel.
- Der erste Streckenschritt einer Einheit beginnt bei Zählerstand null, wenn er der erste Programmschritt ist. Sonst speichert die App den Zähler beim Eintritt. Die Reststrecke ist die Vorgabe abzüglich des seitdem gemessenen Zuwachses. Die Anzeige rundet verbleibende Meter auf.
- Ein Schritt endet beim ersten Prüfen mit erreichter Distanz oder bei bestätigtem manuellem Wechsel. Die Aktivzeit läuft bei einem ausbleibenden Messwert weiter, die Reststrecke bleibt stehen. Nach fünf Sekunden ohne akzeptierten Wert erscheint ein Hinweis. Pausen halten beide Zähler an.
- Die Genauigkeit des Übergangs hängt vom Messintervall, der Streckenfilterung und dem Zeitpunkt der nächsten Prüfung ab. Eine Messung kann die Vorgabe überschreiten. Diese Meter zählen zum beendeten Schritt. Ein Wert beendet höchstens einen Schritt. Der nächste beginnt am selben Zählerstand.
- Das Zieltempo ergibt keine angenommene Laufzeit. Nach dem letzten Schritt läuft die Aufzeichnung bis zum Beenden weiter. Für die Wochenwerte zählt die zusätzliche Zeit zur Sportart der Einheit.

## Formate und Wiederaufnahme

[Planformat 1](../formats/plan-format.md) unterstützt alternativ zu `durationSeconds` das Feld `distanceMeters`. Optional ist eines von `targetZone` und `paceSecondsPerKm` zulässig. Die kompakten Texte früherer Zeitprogramme bleiben unverändert. `4x(run 400m@p330; walk 90@z2)` bezeichnet das obige Beispiel mit 5:30 min/km beim Laufen und Zone 2 beim Gehen. Das Suffix `m` kennzeichnet Meter, `@p` Sekunden je Kilometer und `@z` die Pulszone. Schnelleinstellungen speichern zusätzliche Angaben unter getrennten Schlüsseln mit dem Präfix `v2`.

Die Schrittereignisse `STEP` speichern Eingang und Abschluss eines Streckenschritts im Format `meters2|index|basis|aktivMs|manuell|messung`. Der Index zählt die entfalteten Wiederholungen ab null. Die Basis und die Messung stehen in Metern. Beim Eingang sind Aktivzeit und Messung leer. Der Abschluss enthält die aktive Dauer, ein manuelles Kennzeichen 0 oder 1 und bei positivem Zuwachs die gemessene Strecke. Die ursprüngliche Vorgabe bleibt erhalten.

Beim Fortsetzen liest die App die letzte Marke jedes Schritts. Die gemessenen Dauern bestimmen die Lage der folgenden Schritte. Bei einer nachträglichen Kürzung bleiben Marken nach dem neuen Ende für die Auswertung unberücksichtigt. Ein noch offener Schritt erhält nur die bis zum wirksamen Ende verstrichene aktive Zeit.

Der Soll-Ist-Vergleich stellt den Streckenvorgaben die tatsächlich gemessenen Meter abgeschlossener Streckenschritte derselben Bewegung gegenüber. Die Gesamtstrecke kann davon abweichen, etwa durch Einlaufen, Wegstrecken während Zeitabschnitten, manuelle Korrekturen und geschätzte GPS-Lücken. Für gemischte Programme gibt es keine geschätzte Gesamtzeit oder Gesamtstrecke.

## Prüffälle

- `DistanceIntervalsTest` prüft Wiederholungen, Messausfall, Überschreiten der Vorgabe, Wiederaufnahme, manuelle Wechsel, Ansagefolge und alte Zeitprogramme.
- `DistancePlanTest` prüft die Feldkombinationen im Plan und die getrennten Sollwerte.
- `IntervalSetupTest` und `StepEditorTest` prüfen Entwürfe, Zielwechsel, gespeicherte Einstellungen und vorhandene Schrittidentitäten.
- `DistanceRecordingTest` prüft Soll-Ist, Bewegungszeiten und nachträgliches Kürzen mit Rücknahme.
