# Life Fitness · Felder des Abschluss-QR

Stand 29.12.2026. [Life Fitness Connect](https://support.lifefitness.com/hc/en-us/articles/29866180846999-Life-Fitness-Connect-App-New-Connecting-to-Life-Fitness-Cardio-Equipment) bestätigt die Übernahme der Trainingsübersicht per QR am Ende. Eine öffentliche Spezifikation der JSON-Kürzel habe ich nicht gefunden. Die [Offline-Vorschau](life-fitness.md) öffnet den Link nicht.

## Kennungen und Typ

- `id` und `bs` sind zwei UUID-förmige Kennungen. Welche davon etwa eine Sitzung oder ein Gerät bezeichnet, ist offen. Keine als eindeutigen Schlüssel für Trainings verwenden.
- `t` im JSON (Beispiel `137`) bleibt ungeklärt. Der äußere URL-Parameter `t=c` ist davon unabhängig auszulesen. Er gehört zum erkannten Linkformat, `r` enthält das Base64-kodierte JSON. Der LFopen-Wert für ein Gerätetraining ist `2`, daraus ergibt sich keine Zuordnung für `137`.

## Messwerte

Die Android-Dokumentation von LFopen 1.1.1 nennt in [WorkoutResult](https://software.lfconnect.com/lfopen/1.1.1/androidapidocs/com/lf/api/models/WorkoutResult.html) vergleichbare Größen und in den [Konstanten](https://software.lfconnect.com/lfopen/1.1.1/androidapidocs/constant-values.html) `1` für metrisch und `0` für imperial. Das stützt die Lesart von `u` als Einheitensystem und `v` als Wert. Ob der QR dieselben Codes durchgehend verwendet, bleibt offen.

| JSON | Lesart | Grundlage |
| --- | --- | --- |
| `dt` | Konsolenzeit mit UTC-Versatz | Datumsformat eindeutig, Start oder Ende offen |
| `et` | Dauer in Sekunden | LFopen ElapsedTime und Rechenprobe |
| `d`, `as`, `ap` | Strecke, mittleres Tempo in km/h, mittlere Pace in min/km bei `u=1` | LFopen Distance, AverageSpeed, AveragePace und Rechenprobe |
| `c`, `dc` | Kalorien, zurückgelegter Höhenunterschied | plausibel nach Calories und Distanceclimbed, Einheit von `dc` offen |
| `ai`, `al`, `ahr`, `ar` | mögliche Mittelwerte für Steigung, Belastungsstufe, Herzfrequenz und Umdrehungen pro Minute | LFopen kennt diese Größen, die Kürzel sind unbestätigt |
| `am`, `aw` | eventuell mittlere MET und Watt | nur Vermutung, insbesondere Skalierung von `am` offen |
| `aspm`, `asl` | eventuell mittlere Schrittfrequenz und Schrittlänge | nur Vermutung, Gerätebezug offen |

Rechenprobe am synthetischen Beispiel: 4 Sekunden bei 0,8 km/h ergeben gerundet 0,0009 km und 75:00 min/km. Die Zahlen passen auch bei konsistenten Meileneinheiten zusammen. Die Rechnung allein bestätigt das Einheitensystem somit nicht.

## Abgleich mit Athlete

[LifeFitnessQr.kt](../../app/src/main/kotlin/malteish/athlete/sensor/LifeFitnessQr.kt) verlangt `dt` mit Versatz und eine nichtnegative ganzzahlige Dauer `et`. Die Vorschau übernimmt `d`, `as` und `ap` nur bei `u=1`. Alle übrigen Felder bleiben im Original-JSON sichtbar. Das passt zum Kenntnisstand. Auch eine Null im Rohtext belegt keine tatsächliche Messung.

Nächster Vergleich vor Ort: Zwei Abschlüsse derselben Konsole und einen einer zweiten Konsole lokal vergleichen. Nur festhalten, welche Kennungen wechseln. Für die Messwerte die sichtbare Zusammenfassung mit Einheiten und möglichst von null verschiedenen Werten abgleichen.
