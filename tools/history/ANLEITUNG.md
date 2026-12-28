# Athlete · Trainingsverlauf und Tagebuch prüfen

Dieses Paket prüft Dateien im Format `athlete-history`, Version 1. Für Übungsdefinitionen in der Datei und Krafttrainings ohne Uhrzeit in der Statistik brauchst du **Athlete ab 0.28.0**. Die App liest auch bisherige Verlaufsdateien.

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

Die mitgelieferte [Beispieldatei](beispiel.json) sollte mit `1 file(s), 0 error(s)` abschließen. Sie enthält erfundene Daten. Beim Import in die App würden vier Übungen, zwei Trainings und eine Tagebuchnotiz angelegt.

## Übungen zuordnen

1. **Eingebaute Übung** — Verwende die genaue `athlete:`-Referenz aus dem [Katalog](KATALOG.md). Prüfe Variante, Messprofil und Bedeutung des Gewichts. Beim stehenden Langhantel-Schulterdrücken gilt `athlete:overhead-press` mit Gesamtgewicht. Bei `athlete:dumbbell-shoulder-press` gilt das Gewicht einer Hantel.
2. **Eigene Übung** — Definiere die Übung einmal in `exercises` auf der obersten Ebene neben `sessions`. Verwende in allen Trainings dieselbe Referenz. Die App zeigt neue Übungen in der Vorschau und legt sie beim Import an. Auch unbenutzte Definitionen werden angelegt.
3. **Schon auf dem Gerät vorhanden** — Übernimm die Referenz aus dem JSON-Export unter Profil → Kraftdaten. Bei identischem Namen, Messprofil und Lastkonvention wird die Übung wiederverwendet. Bei einer Abweichung bricht die App den gesamten Import ab. Vorhandene Zusatzinformationen bleiben erhalten.

```json
{
  "format": "athlete-history",
  "schemaVersion": 1,
  "timeZone": "Europe/Berlin",
  "exercises": [
    {"ref": "local:handstand", "name": "Handstand", "profile": "reps"}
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

Definiere eine Referenz je Datei höchstens einmal. Wiederhole die gleiche Definition in jeder Datei, die du unabhängig prüfen und importieren willst. Ohne Definition warnt der Checker bei einer lokalen Referenz. Die App akzeptiert sie dann nur, wenn sie die Übung bereits kennt. Die Angaben auf deinem Telefon kann der Checker nicht überprüfen.

### Messprofile je Satz

| profile | Pflicht | Zusätzlich möglich |
|---|---|---|
| `reps` | `reps` | — |
| `bodyweight_reps` | `reps` | `load` als Zusatzgewicht, negativ für Unterstützung |
| `weight_reps` | `reps` | `load` |
| `time` | `durationSeconds` | — |
| `weight_time` | `durationSeconds` | `load` |
| `distance_weight` | `distanceMeters` | `load` |
| `distance_time` | `distanceMeters` | `durationSeconds` |
| `machine_level` | `reps` | `load` mit Einheit `level` |

Schreibe jeden Satz einzeln. Lasten stehen etwa als `"load": {"value": 12.5, "unit": "kg"}` mit höchstens drei Nachkommastellen. Bei Gewichten sind kg und lb erlaubt. Die App rechnet lb auf Gramm um. Wiederholungen, Sekunden und Meter je Satz sind ganzzahlig. Optional sind `warmup`, `drop`, `failure` als Wahrheitswerte sowie `rir` von 0 bis 10 in halben Schritten. An der Übung sind zusätzlich `note` und `superset` als positive Gruppennummer möglich.

**Handstand und Halteübungen** — Zählst du Versuche, verwende `reps`. Misst du die Haltezeit, verwende `time` mit `durationSeconds`. Für beide Auswertungen getrennte Referenzen vergeben. Bei unklaren Bezeichnungen wie „Core“ eine eigene Referenz behalten, bis die Variante geklärt ist.

**Gehen im Krafttraining** — Bei bekannter Strecke je Abschnitt steht `distanceMeters` direkt im jeweiligen Satz mit Profil `distance_time`. Ist nur eine Gesamtstrecke für mehrere Zeitabschnitte bekannt, verwende eine eigene Übung mit Profil `time` und erhalte die Gesamtstrecke einmal als Übungsnotiz. So entstehen keine erfundenen Teilstrecken. Eine solche Notiz geht nicht in die Distanzstatistik ein. Für einen selbstständigen Spaziergang verwende eine eigene Sitzung mit `sport: "walking"` und der Strecke auf Sitzungsebene.

### Beispiel für die Konvertierung eines Altdatenbestands

Wenn die alten Bezeichnungen keine eindeutige Katalogvariante erkennen lassen, kannst du sie zunächst getrennt übernehmen. Der folgende Block gehört neben `sessions` in das oberste Objekt. Er setzt voraus, dass Handstandversuche und Rumpfübungen gezählt wurden und dass die Gewichtsangaben die Gesamtlast meinen. Prüfe diese Annahmen vor dem Import.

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

- Pro Datei gelten UTF-8, gültiges JSON, maximal 8 MiB für die App und eine IANA-Zeitzone wie `Europe/Berlin`. Unbekannte Werte weglassen. Pro Training sind `id`, `date` im Format JJJJ-MM-TT und `sport` erforderlich. IDs folgen denselben Zeichenregeln wie der Teil nach `local:`. Sie bleiben über Dateien hinweg stabil und sind für Trainings und Tagebuch gemeinsam eindeutig.
- Für `strength` zählt bereits das Datum. Vorhandene Sätze fließen in Übungsverlauf, Wiederholungen und Bestleistungen ein. Bei fehlender Dauer bleibt die zeitabhängige Belastung unbekannt. Die Summe der Satzzeiten wird nicht als Trainingsdauer verwendet. Eine bekannte `durationSeconds` zählt auch ohne `startTime`. Ohne Muskelzuordnung liefert eine neue Übung keine muskelspezifische Aufteilung.
- Für `walking`, `running`, `cycling`, `inline_skating` und `other` braucht die Trainingsstatistik Startzeit und Dauer. Fehlt eines davon, erscheint der Eintrag nur im Kalender. Bei `other` ist `sportName` Pflicht.
- Optional sind unter anderem `startTime` im Format HH:MM:SS, eine abweichende `timeZone`, `durationSeconds` von 1 bis 86400, `outdoor`, `rpe` von 0 bis 10 und `note`. Die App prüft auch die tatsächliche Ortszeit bei Zeitumstellungen und lehnt zukünftige Trainingszeiten ab.
- Tagebuchnotizen stehen in `journal` mit `id`, `date`, `note` und optionalem `endDate` einschließlich. Für reine Tagebuchdateien bleibt `"sessions": []` vorhanden. Mindestens ein Training oder eine Notiz ist erforderlich. Das [Schema](athlete-history-v1.schema.json) enthält alle Felder und Grenzen.

## Meldungen und Import

`output.json:48:13 $.sessions[2].exercises[0].sets[1].reps` bezeichnet Zeile 48, Spalte 13, drittes Training, erste Übung, zweiten Satz. Die Zählung in eckigen Klammern beginnt bei 0. Bei fehlenden Feldern zeigt die Position auf das umgebende Objekt. Exitcode 0 bedeutet keine Fehler, 1 ungültige Daten und 2 ein Installations- oder Dateiproblem.

Erstelle vor größeren Importen eine Sicherung. Öffne **Profil → Daten und Sicherung → Trainingsverlauf und Tagebuch**. Wähle die Datei, prüfe die Vorschau und tippe auf **Importieren**. Gleiche ID und gleicher Inhalt werden übersprungen. Eine bereits verwendete ID mit geändertem Inhalt stoppt die ganze Datei. Verschiedene IDs gelten auch bei gleichem Datum als unterschiedliche Trainings.

**Umstieg von 0.27.0** — Lies die ursprüngliche Datei erneut ein, um bisher nur im Kalender gespeicherte Krafttrainings in die Statistik zu übernehmen. Behalte IDs und Trainingsinhalt bei. Die Vorschau zeigt diese Übernahmen gesondert an. Ein weiterer Import erzeugt keine Kopien.
