# Training aus einer Tabelle importieren

**Entwurf für CSV v1 vom 30.12.2026.** [Leere Vorlage](vorlage.csv) · [Ausgefülltes Beispiel](trainingsverlauf.csv)

Die Vorlage lässt sich in einer Tabellenkalkulation ausfüllen. Die App liest bisher [Athlete History v1](ANLEITUNG.md) als JSON. Die folgenden Regeln beschreiben den geplanten CSV-Import.

## Eine Zeile pro Übung

Trage in jeder Zeile Datum, Übung und Kategorie ein. Für eine zweistündige Radtour und drei Sätze Bankdrücken am selben Tag brauchst du zwei Zeilen. Auch eine zweite Radtour bekommt eine eigene Zeile. Nur die drei Pflichtspalten müssen in jeder Datei vorkommen.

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

## Was der Importdialog klären soll

1. **Datei prüfen.** Fehler mit Zeile, Spalte, eingetragenem Wert und Korrekturhinweis anzeigen. Die lokale Zeitzone für die Datei vorschlagen und änderbar machen. Mehrdeutige oder unmögliche Uhrzeiten beim Zeitwechsel zur Klärung vorlegen.
2. **Übungen zuordnen.** Pro Kombination aus Kategorie und Name einmal fragen, wenn die Zuordnung offen ist. Passende vorhandene Übungen vorschlagen und „Neu anlegen“ anbieten. Ähnliche Namen nie automatisch zusammenlegen. Bei neuer Kraftübung Messprofil und gegebenenfalls Gesamtgewicht oder Gewicht pro Seite klären. Die Auswahl für alle betroffenen Zeilen zeigen und einzelne Ausnahmen ermöglichen. Neue Ausdauerübungen wie Paddeln sollen unter ihrem Namen wiederverwendbar sein.
3. **Trainings prüfen.** Jede Ausdauerzeile ergibt ein Training. Kraftzeilen eines Tages zunächst in Dateireihenfolge als gemeinsames Training vorschlagen. Verschiedene bekannte Beginnzeiten getrennt vorschlagen. Bei mehreren Einheiten die Zeilen ohne Uhrzeit zuordnen lassen. Die Vorschau erlaubt Teilen und Zusammenführen. Wiederholte Übungen bleiben eigene Einträge.
4. **Speichern.** Vorschau mit Trainings, Sätzen, neuen Übungen, Tagesnotizen und möglichen Dubletten zeigen. Unveränderten Wiederimport erkennen, identische Zeilen innerhalb der Datei einzeln erhalten. Konflikte mit vorhandenen Daten vor dem Schreiben klären. Erst nach Übernahme alles gemeinsam speichern. Abbrechen hinterlässt auch keine neuen Übungen.

## Grenzen der heutigen App

Der [bisherige Import](../../app/src/main/kotlin/malteish/athlete/history/HistoryFormat.kt) hat getrennte Speicherwege. Für die Umsetzung gelten folgende Prüfbeispiele.

- Das Beispiel ergibt vier Trainings, davon ein Krafttraining mit zwei Übungen und fünf Sätzen, sowie eine Tagesnotiz. Die Radtour dauert 7200 Sekunden und umfasst 42 500 Meter. Beim Inlinern bleibt der Beginn unbekannt.
- Der Übungskommentar gehört bei Kraft zum Übungseintrag, bei Ausdauer zum einzelnen Training. Der Tageskommentar gehört ins Tagebuch.
- Ohne Dauer erscheint Ausdauer bisher nur im Kalender. Das muss die Vorschau ausweisen. Eine freie Sportart landet bisher unter `other` mit `sportName`. Für dauerhaft auswählbare eigene Ausdauerübungen braucht die App eine Erweiterung.
- Die CSV-Werte für Dauer und Strecke gelten für die ganze Zeile. Bei Kraft lassen sie sich bei einem einzelnen passenden Satz diesem zuordnen. Bei mehreren Sätzen keine Aufteilung erfinden. Fehlende Pflichtwerte des [Messprofils](KATALOG.md), Lücken zwischen Sätzen, Satzwerte bei Ausdauer und nicht speicherbare Angaben zur Klärung anzeigen. Ohne verlustfreie Zuordnung oder ausdrückliche Korrektur bleibt die Übernahme gesperrt.
