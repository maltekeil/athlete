# Athlete · Dateiformat für Trainingsverlauf und Tagebuch

**Format `athlete-history`, Version 1 · Stand 28.12.2026**

Maßgeblich für die Struktur ist das [JSON-Schema](athlete-history-v1.schema.json). Diese Anleitung beschreibt die Bedeutung der Felder und die zusätzlichen Prüfregeln. [Beispieldatei](beispiel.json) und [Übungskatalog](KATALOG.md) gehören zur gleichen Fassung. Die Formatprüfung ist unabhängig von einer bestimmten App-Version und von den Daten auf einem Gerät.

## Aufbau einer Datei

| Feld auf oberster Ebene | Pflicht | Bedeutung |
|---|---|---|
| `format` | ja | Exakt `"athlete-history"` |
| `schemaVersion` | ja | Zahl `1` |
| `timeZone` | ja | IANA-Zeitzone, beispielsweise `Europe/Berlin` |
| `exercises` | optional | Definitionen eigener Übungen |
| `sessions` | ja | Liste der Trainings, bei reinen Tagebuchdateien `[]` |
| `journal` | optional | Liste der Tagebuchnotizen |

Mindestens eine der Listen `sessions` oder `journal` muss Einträge enthalten. Zusätzliche Felder und `null` sind unzulässig. `exercises` auf Dateiebene definiert Übungen. `sessions[].exercises` enthält die ausgeführten Übungen mit Referenz und Sätzen in ihrer ursprünglichen Reihenfolge. Eine Übung im Training hat mindestens einen Satz. Sind keine Satzdetails bekannt, lasse die Übungsliste am Training weg.

## Schnellstart

Entpacke das ZIP. Öffne im entpackten Ordner ein Terminal. Du brauchst Python ab 3.10 und ein normales Benutzerkonto. Der Checker arbeitet lokal, verändert keine Dateien und sendet keine Trainingsdaten. Für die einmalige Installation der Pakete braucht pip eine Verbindung zur Paketquelle.

**Windows mit PowerShell**

```powershell
py -m venv .venv
.venv\Scripts\python.exe -m pip install --requirement requirements.txt
.venv\Scripts\python.exe check_history.py beispiel.json
.venv\Scripts\python.exe check_history.py output.json
```

**Linux und macOS**

```sh
python3 -m venv .venv
.venv/bin/python -m pip install --requirement requirements.txt
.venv/bin/python check_history.py beispiel.json
.venv/bin/python check_history.py output.json
```

Ersetze `output.json` durch deinen Dateipfad. Mehrere Dateien kannst du hintereinander angeben. Der Checker findet dabei auch doppelte Trainings- und Tagebuch-IDs sowie widersprüchliche Übungsdefinitionen über Dateigrenzen hinweg. Schema und Checker müssen im selben Ordner bleiben.

Die mitgelieferte [Beispieldatei](beispiel.json) sollte mit `1 file(s), 0 error(s)` abschließen. Sie enthält erfundene Daten. Sie enthält vier Übungsdefinitionen, zwei Trainings und eine Tagebuchnotiz.

## Übungen zuordnen

1. **Eingebaute Übung** — Verwende die genaue `athlete:`-Referenz aus dem [Katalog](KATALOG.md). Prüfe Variante, Messprofil und Bedeutung des Gewichts. Beim stehenden Langhantel-Schulterdrücken gilt `athlete:overhead-press` mit Gesamtgewicht. Bei `athlete:dumbbell-shoulder-press` gilt das Gewicht einer Hantel. Bei Handständen unterscheidet der Katalog, ob Bauch oder Rücken zur Wand zeigt oder ob du frei stehst.
2. **Eigene Übung** — Definiere die Übung einmal in `exercises` auf der obersten Ebene neben `sessions`. Verwende in allen Trainings dieselbe Referenz.
3. **Wiederverwendung** — Bei gleicher Referenz müssen Name, Messprofil und Lastkonvention über Dateien hinweg übereinstimmen. Eine fehlende Lastkonvention entspricht `total`. Bei unterschiedlichen Varianten oder Messprofilen vergib unterschiedliche Referenzen.

```json
{
  "format": "athlete-history",
  "schemaVersion": 1,
  "timeZone": "Europe/Berlin",
  "exercises": [
    {"ref": "local:handstand", "name": "Handstand", "profile": "attempts_time"}
  ],
  "sessions": [
    {
      "id": "kraft-1",
      "date": "2021-05-01",
      "sport": "strength",
      "exercises": [
        {"exercise": "local:handstand", "sets": [{"reps": 3}, {"reps": 2}]}
      ]
    }
  ]
}
```

`ref`, `name` und `profile` sind Pflicht. Nach `local:` folgen 1–64 Kleinbuchstaben, Ziffern, Punkte, Unterstriche oder Bindestriche. Beginne mit einem Buchstaben oder einer Ziffer. Der Anzeigename darf bis zu 200 Zeichen lang sein. `loadConvention` ist optional. `total` steht für das Gesamtgewicht und ist der Standard. `per_side` bedeutet das Gewicht einer Seite. Keine automatische Verdopplung.

Vier weitere Angaben sind ab Athlete 0.34.0 möglich. Ältere Versionen lehnen Dateien damit ab.

| Feld | Bedeutung |
|---|---|
| `variantOf` | Referenz der Übung, von der diese eine Variante ist. Eine lokale Referenz muss in der Datei oder in der App definiert sein. |
| `category` | `strength` (Standard), `skill` für Fertigkeiten, `mobility` für Balance und Beweglichkeit, `endurance` oder `wellness` |
| `primaryMuscles` | Muskelgruppen, die die Übung vor allem trainiert |
| `secondaryMuscles` | Muskelgruppen, die außerdem beteiligt sind |

Als Muskelgruppen gelten `chest`, `lats`, `upper_back`, `lower_back`, `front_delts`, `side_delts`, `rear_delts`, `rotator_cuff`, `biceps`, `triceps`, `forearms`, `abs`, `obliques`, `glutes`, `abductors`, `adductors`, `hip_flexors`, `quadriceps`, `hamstrings`, `calves`, `shins`, `feet`. Ist die Übung in der App schon vorhanden, bleiben dort Muskeln, Kategorie und Zuordnung, wie sie sind.

Definiere eine Referenz je Datei höchstens einmal. Wiederhole die gleiche Definition in jeder Datei, die du unabhängig prüfen und importieren willst. Ohne Definition warnt der Checker bei einer lokalen Referenz. Das Messprofil bleibt dann ungeprüft. Für eine eigenständig prüfbare Datei definiere jede verwendete `local:`-Referenz in derselben Datei.

### Messprofile je Satz

| profile | Pflicht | Zusätzlich möglich |
|---|---|---|
| `reps` | `reps` | — |
| `bodyweight_reps` | `reps` | `load` als Zusatzgewicht, negativ für Unterstützung |
| `weight_reps` | `reps` | `load` |
| `time` | `durationSeconds` | — |
| `weight_time` | `durationSeconds` | `load` |
| `bodyweight_time` | `durationSeconds` | `load` als Zusatzgewicht, negativ für Unterstützung |
| `distance_weight` | `distanceMeters` | `load` |
| `distance_time` | `distanceMeters` | `durationSeconds` |
| `machine_level` | `reps` | `load` mit Einheit `level` |
| `attempts_time` | `reps` als Zahl der Versuche | `durationSeconds` als beste Haltezeit |

Schreibe jeden Satz einzeln. Lasten stehen etwa als `"load": {"value": 12.5, "unit": "kg"}` mit höchstens drei Nachkommastellen. Bei Gewichten sind kg und lb erlaubt. Die Einheit gehört immer zur Last. Wiederholungen, Sekunden und Meter je Satz sind ganzzahlig. Optional sind `warmup`, `drop`, `failure` als Wahrheitswerte sowie `rir` von 0 bis 10 in halben Schritten. An der Übung sind zusätzlich `note` und `superset` als positive Gruppennummer möglich. Gleiche Gruppennummern innerhalb eines Trainings kennzeichnen einen Supersatz.

**Handstand und Halteübungen** — Verwende `attempts_time`. `reps` zählt die Versuche, `durationSeconds` nennt die beste Haltezeit, falls sie bekannt ist. Wird jede Haltezeit einzeln gemessen, passt auch `time`. Bei unklaren Bezeichnungen wie „Core“ eine eigene Referenz behalten, bis die Variante geklärt ist.

**Gehen im Krafttraining** — Bei bekannter Strecke je Abschnitt steht `distanceMeters` direkt im jeweiligen Satz mit Profil `distance_time`. Ist nur eine Gesamtstrecke für mehrere Zeitabschnitte bekannt, verwende eine eigene Übung mit Profil `time` und erhalte die Gesamtstrecke einmal als Übungsnotiz. So entstehen keine erfundenen Teilstrecken. Eine solche Notiz geht nicht in die Distanzstatistik ein. Für einen selbstständigen Spaziergang verwende eine eigene Sitzung mit `sport: "walking"` und der Strecke auf Sitzungsebene.

### Beispiel für die Konvertierung eines Altdatenbestands

Wenn die alten Bezeichnungen keine eindeutige Katalogvariante erkennen lassen, kannst du sie zunächst getrennt übernehmen. Der folgende Block gehört neben `sessions` in das oberste Objekt. Er setzt voraus, dass Handstandversuche und Rumpfübungen gezählt wurden und dass die Gewichtsangaben die Gesamtlast meinen. Prüfe diese Annahmen vor der Zuordnung.

```json
"exercises": [
  {"ref":"local:handstand","name":"Handstand","profile":"reps"},
  {"ref":"local:shoulder-press","name":"Schulterdrücken","profile":"weight_reps","loadConvention":"total"},
  {"ref":"local:core","name":"Rumpfübung","profile":"reps"},
  {"ref":"local:hip-lift","name":"Hüftheben","profile":"weight_reps","loadConvention":"total"},
  {"ref":"local:walking","name":"Gehen nach Zeit","profile":"time"},
  {"ref":"local:sitting","name":"Sitzen","profile":"time"}
]
```

Ändere bei genau diesen sechs Bezeichnungen die Verweise in den Trainings von `athlete:` auf `local:`. Belasse alle echten Katalogreferenzen wie `athlete:squat` unverändert. Bei `local:walking` mit diesem Zeitprofil ist zum Beispiel folgender Eintrag gültig.

```json
{"exercise":"local:walking","note":"Gesamtstrecke 250 m","sets":[{"durationSeconds":90},{"durationSeconds":120}]}
```

Falls „Sitzen“ nur eine Pause meint, halte es als Notiz fest. Als eigene Übung würde es in der Satzstatistik zählen.

## Training, Zeit und Tagebuch

- Pro Datei gelten UTF-8, gültiges JSON ohne doppelte Schlüssel und eine IANA-Zeitzone wie `Europe/Berlin`. Unbekannte Werte weglassen. Pro Training sind `id`, `date` im Format JJJJ-MM-TT und `sport` erforderlich. IDs folgen denselben Zeichenregeln wie der Teil nach `local:`. Sie bleiben über Dateien hinweg stabil und sind für Trainings und Tagebuch gemeinsam eindeutig.
- Für `strength` genügt ein Datum ohne Uhrzeit und Dauer. Das ist ein Training mit auswertbaren Sätzen, auch wenn Zeitangaben fehlen. Bei fehlender Dauer bleibt die zeitabhängige Belastung unbekannt. Die Summe der Satzzeiten wird nicht als Trainingsdauer verwendet. Eine bekannte `durationSeconds` zählt auch ohne `startTime`.
- Für `walking`, `running`, `cycling`, `inline_skating` und `other` sind Startzeit und Dauer ebenfalls optional. Bei `other` ist `sportName` Pflicht. Bei allen anderen Sportarten ist es optional. `distanceMeters` auf Trainingsebene ist nur für Ausdauer erlaubt und darf Nachkommastellen enthalten.
- Eine Stunde Radfahren ohne bekannte Uhrzeit wird als `{"id":"rad-1","date":"2020-05-01","sport":"cycling","durationSeconds":3600}` erfasst. Für Inliner verwende `inline_skating`. Lass `startTime` weg, wenn die Uhrzeit unbekannt ist. `00:00:00` bedeutet einen tatsächlichen Start um Mitternacht.
- Das Datum reicht für die Ausdauerstatistik. Ohne Dauer zählt der Eintrag ab Athlete 0.33.0 als Einheit und fehlt nur in Zeitsummen. Steht nur die Startzeit da, bleibt er im Kalender. Athlete 0.28.0 brauchte für die Statistik zusätzlich die Startzeit. Nach dem Update dieselbe Datei mit unveränderten IDs und Werten erneut importieren. Die Vorschau weist bisherige Kalendereinträge gesondert aus. Bereits gezählte Trainings werden übersprungen.
- `sportName` wird bei `other` zu einer eigenen Aktivität in der App, etwa Klettern oder Eisbaden. In der optionalen Liste `activities` auf oberster Ebene legst du fest, ob sie als Training zählt: `{"name":"Eisbaden","countsAsTraining":false}`. Ohne Angabe zählt sie. Heißt eine Aktivität wie eine eigene Übung, gehören beide zusammen, und deren Sätze gelten nicht als Kraft. Vorhandene Aktivitäten behalten ihren Schalter. Ältere App-Versionen lehnen Dateien mit `activities` ab.
- Optional sind unter anderem `startTime` im Format HH:MM:SS, eine abweichende `timeZone`, `durationSeconds` von 1 bis 86400, `outdoor`, `rpe` von 0 bis 10 und `note`. Verwende lokale Zeiten in der angegebenen Zeitzone. Eine Zeitzone am Training hat Vorrang vor der Zeitzone der Datei.
- Tagebuchnotizen stehen in `journal` mit `id`, `date`, `note` und optionalem `endDate` einschließlich. Für reine Tagebuchdateien bleibt `"sessions": []` vorhanden. Mindestens ein Training oder eine Notiz ist erforderlich. Das [Schema](athlete-history-v1.schema.json) enthält alle Felder und Grenzen.

## Meldungen und Prüfgrenzen

`output.json:48:13 $.sessions[2].exercises[0].sets[1].reps` bezeichnet Zeile 48, Spalte 13, drittes Training, erste Übung, zweiten Satz. Die Zählung in eckigen Klammern beginnt bei 0. Bei fehlenden Feldern zeigt die Position auf das umgebende Objekt. Exitcode 0 bedeutet keine Fehler, 1 ungültige Daten und 2 ein Installations- oder Dateiproblem.

Der Checker prüft Schema, eindeutige IDs, Kalenderdaten, Zeitzonennamen, Reihenfolge der Tagebuchdaten, Referenzen, Messprofile und Lasten. Er prüft keine Gerätekataloge, keine Sommerzeitüberschneidungen und keine zeitliche Plausibilität gegenüber dem heutigen Datum. Ein bestandener Formatcheck sagt nichts darüber aus, welche App-Version die Datei verarbeiten kann.
