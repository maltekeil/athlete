# Training aus einer Tabelle importieren

**CSV v1 vom 30.12.2026.** [Leere Vorlage](vorlage.csv) · [Ausgefülltes Beispiel](trainingsverlauf.csv)

Öffne **Daten und Sicherung → Trainingsverlauf und Tagebuch → Verlaufsdatei auswählen**. Athlete erkennt CSV und [Athlete History v1](ANLEITUNG.md) als JSON am Inhalt. Die Datei darf bis zu 8 MiB groß sein. Für den ersten Versuch eignet sich das ausgefüllte Beispiel. Du kannst die Vorschau abbrechen, ohne Daten zu speichern.

## Tage ohne Training

Für eine [Datei mit Tageskommentaren](tageskommentare.csv) genügen zwei Spalten.

```csv
Datum;Tageskommentar
2026-05-07;Ruhetag
```

Auch in der vollständigen Vorlage kannst du nur `Datum` und `Tageskommentar` ausfüllen. Lass alle anderen Zellen dieser Zeile leer. Im Kalender kannst du den Monat auswählen und die Notiz am eingetragenen Datum lesen. Es entsteht kein Training und „Ruhetag“ im Text setzt keinen Pausenmarker. Wenn du später eine Übung am selben Tag ergänzt, bleibt der Kommentar erhalten.

## Eine Zeile pro Übung

Trage in jeder Trainingszeile Datum, Übung und Kategorie ein. Für eine zweistündige Radtour und drei Sätze Bankdrücken am selben Tag brauchst du zwei Zeilen. Auch eine zweite Radtour bekommt eine eigene Zeile.

| Datum | Übung | Kategorie | Dauer_min | Entfernung_km | Gewicht_kg_1 | Wdh_1 | Gewicht_kg_2 | Wdh_2 | Gewicht_kg_3 | Wdh_3 |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 2026-05-04 | Radfahren | Ausdauer | 120 | 42,5 | | | | | | |
| 2026-05-04 | Bankdrücken | Kraft | | | 50 | 10 | 52,5 | 8 | 55 | 6 |
| 2026-05-04 | Liegestütz | Kraft | | | | 12 | | 10 | | |

Die Tabelle zeigt einen Ausschnitt. In der Vorlage stehen Uhrzeit und Kommentare vor den Sätzen, damit sie auch bei vielen Sätzen leicht erreichbar bleiben.

| Spalte | Eingabe |
|---|---|
| `Datum` | Lokales Kalenderdatum, z. B. `2026-05-04` oder `04.05.2026`. |
| `Übung` | Frei gewählter Name mit höchstens 200 Zeichen, auch für neue Ausdauerübungen. |
| `Kategorie` | `Kraft` oder `Ausdauer`. |
| `Uhrzeit` | Optionaler lokaler Beginn als `08:30` oder `08:30:15`. Leer bedeutet unbekannt. `00:00` bedeutet Mitternacht. |
| `Dauer_min` | Dauer in Minuten, z. B. `90` für anderthalb Stunden. Muss in ganzen Sekunden darstellbar sein, von 1 bis 86 400 Sekunden. |
| `Entfernung_km` | Strecke in Kilometern von 0 bis 1000. |
| `Übungskommentar` | Freitext zu dieser Zeile, z. B. „Letzter Satz schwer“. |
| `Tageskommentar` | Freitext zum Datum, einmal in einer beliebigen Zeile dieses Tages. |
| `Gewicht_kg_N` | Last in Kilogramm für Satz N, bis zu drei Nachkommastellen. Bei Eigengewicht ohne Zusatzlast leer lassen. |
| `Wdh_N` | Wiederholungen in Satz N als ganze Zahl von 0 bis 1000. |

**Sätze ergänzen.** Kopiere für den vierten Satz das letzte Spaltenpaar und benenne es in `Gewicht_kg_4` und `Wdh_4` um. So lässt sich auch Satz 11 eintragen. Jede Zahl bleibt einzeln sortierbar und auswertbar. Eine Spalte für die Satzanzahl entfällt. Nummeriere Paare ab 1 lückenlos. Hinter dem letzten benutzten Satz bleiben die Zellen leer. Wiederhole gleichbleibende Lasten in jedem Satz. Kein Wert wird aus dem vorigen Satz übernommen.

**Kommentare.** Ein leerer Tageskommentar lässt einen vorhandenen Text stehen. Identische Texte am selben Datum ergeben eine Tagesnotiz. Bei unterschiedlichen Texten zeigt der Dialog alle Fassungen mit Zeilennummern zur Auswahl oder Zusammenführung. Das gilt auch bei einer vorhandenen Tagesnotiz in der App. Pro Kommentar sind bis zu 10 000 Zeichen vorgesehen.

## Als CSV speichern

- UTF-8 mit oder ohne BOM, Semikolon als Trennzeichen, Zeilenende LF oder CRLF. Dezimalkomma und Dezimalpunkt sind erlaubt. Einheiten stehen ausschließlich im Spaltennamen. Keine Tausendertrennzeichen.
- Erste Zeile mit den obigen Spaltennamen in beliebiger Reihenfolge. Äußere Leerzeichen entfernen. Doppelte und unbekannte Spalten melden. Jede Datenzeile hat so viele Felder wie die Kopfzeile. Vollständig leere Zeilen überspringen.
- Texte mit Semikolon, Zeilenumbruch oder Anführungszeichen in doppelte Anführungszeichen setzen. Ein enthaltenes Anführungszeichen verdoppeln. Beispiel für eine Zelle mit dem Text *Wind; „stark“* mit geraden Anführungszeichen ist `"Wind; ""stark"""`.
- Leer bedeutet unbekannt oder nicht anwendbar. Eine Null ist ein ausdrücklich eingetragener Wert. Keine IDs, Katalogschlüssel oder technischen Versionsfelder nötig.

## So funktioniert die Zuordnung

1. **Zeitzone prüfen.** Die App schlägt die Gerätezone vor. Du kannst sie zum Beispiel auf `Europe/Berlin` ändern. Uneindeutige oder übersprungene Uhrzeiten beim Zeitwechsel bitte in der CSV korrigieren oder leer lassen.
2. **Übungen zuordnen.** Prüfe die Vorschläge für bekannte Namen. Tippe auf „Zuordnen“, um eine Übung zu suchen oder neu anzulegen. Wähle bei Kraft das Messprofil und gegebenenfalls das Gewicht je Seite. Bei Ausdauer kannst du etwa „Paddeln“ neu anlegen. Die Auswahl gilt für alle gleichnamigen Übungen dieser Kategorie. Lege danach Ausnahmen über „Nur diese Zeile“ fest. Eine erneute gemeinsame Auswahl setzt diese Ausnahmen zurück.
3. **Tage prüfen.** Bei unterschiedlichen Tageskommentaren tippe auf den passenden Text oder schreibe eine gemeinsame Fassung. Eine vorhandene Tagesnotiz und ein Pausenkennzeichen bleiben erhalten, solange du die Notiz nicht ausdrücklich änderst. Separate Tagebucheinträge aus JSON bleiben unabhängig.
4. **Krafteinheiten gruppieren.** Gleiche Kennungen am selben Tag bilden ein Training in Dateireihenfolge. Ohne Uhrzeiten genügt ein leeres Feld für ein gemeinsames Training. Trage für zwei Einheiten z. B. A und B ein. Bei einer einzigen bekannten Startzeit schlägt die App sie auch für die übrigen Kraftzeilen des Tages vor. Bei mehreren Zeiten ordne die offenen Zeilen zu. Zwei unterschiedliche Startzeiten können nicht dieselbe Einheit bezeichnen. Jede Ausdauerzeile bleibt ein eigenes Training.
5. **Vorschau öffnen.** Prüfe die Anzahlen und neuen Übungen. „Zuordnung prüfen“ führt zurück. Erst die Importtaste schreibt die Daten zusammen. Bei einem Fehler in der Tabelle berichtige die angegebene Zeile in der Datei und wähle sie erneut aus.

## Wiederimport und Grenzen

- Verwende beim Wiederimport dieselbe Zeitzone, Gruppierung und Zuordnung. Athlete erkennt Krafttrainings an Datum und Kennung, Ausdauer an Datum, Uhrzeit, ursprünglichem Namen und laufender Nummer innerhalb dieser Kombination. Gleiche Zeilen derselben Datei bleiben erhalten. Bei abweichendem Inhalt unter derselben Kennung stoppt die Übernahme. Geänderte Kennungen können neue Trainings erzeugen. Einen Abgleich mit manuell erfassten Trainings oder unabhängigen JSON-IDs gibt es nicht.
- Ohne Dauer zählt Ausdauer als Einheit und fehlt nur in Zeitsummen. Steht nur eine Uhrzeit da, bleibt der Eintrag im Kalender. Eigene Ausdauernamen werden zu eigenen Aktivitäten und sind beim nächsten CSV-Import wieder auswählbar. Die Tabelle enthält keine Angabe für draußen oder drinnen. Stelle den Schalter für jede Ausdauerzeile bei Bedarf von „Drinnen“ auf „Draußen“. Wiederhole die Auswahl beim erneuten Import.
- Bei Kraft gelten Dauer und Strecke für einen einzelnen passenden Satz. Eine Strecke muss dafür in ganzen Metern darstellbar sein. Mehrere Sätze mit einer gemeinsamen Dauer oder Strecke, fehlende Satzwerte, unpassende [Messprofile](KATALOG.md) und Lücken zwischen Sätzen blockieren die Übernahme.
- Das Beispiel ergibt nach der Neuanlage von Paddeln vier Trainings, davon ein Krafttraining mit zwei Übungen und fünf Sätzen, sowie eine Tagesnotiz. Die Radtour dauert 7200 Sekunden und umfasst 42 500 Meter. Beim Inlinern bleibt der Beginn unbekannt.
