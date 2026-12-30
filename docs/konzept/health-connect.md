# Welche Daten braucht der gemeinsame Tag?

Die [Anleitung zu Health Connect und Dateien](../health-connect.md) beschreibt Einrichtung, Berechtigungen und Quellenwechsel. Für die Wahl des Datenwegs ist entscheidend, ob Tageswerte, Einzelmessungen oder bearbeitbare Details benötigt werden.

| Zweck | Datenweg | Grenze |
|---|---|---|
| Gewicht und Körperwerte fortlaufend auswerten | [openScale über Health Connect](../health-connect.md#vorhandene-openscale-daten-ansehen) | Nur freigegebene Messgrößen der gewählten Quelle gelangen in die Auswertung. |
| Energie und Nährstoffe je Tag auswerten | [Waistline Sync](../health-connect.md#waistline-automatisch-synchronisieren) oder eine Datei mit Tageswerten | Eine Summe enthält weder Produkte noch Rezepte. |
| Bestehende Daten bearbeiten und zurückgeben | [Detailimport](../health-connect.md#daten-behalten-und-zurückgeben) aus openScale oder Waistline | Ein erneuter Detailimport ersetzt nach Bestätigung den lokalen Detailbestand der gewählten App einschließlich Bearbeitungen. |

## Auswahl der Quelle

Eine Wiegung kann in einer Datei und in Health Connect vorkommen. Für die Auswertung gilt die für den Zeitraum gewählte Quelle. Ein Wechsel hat ein Startdatum. So bleibt nachvollziehbar, aus welchem Bestand ein Tageswert stammt.

Eine erfolgreiche leere Antwort kann eine frühere Kopie entfernen. Bei fehlender Berechtigung oder einem Abruffehler bleibt der letzte Stand mit einem Hinweis sichtbar. Für den Vergleich zählt deshalb auch der Zeitpunkt des letzten erfolgreichen Abrufs.

## Sicherung und Rückkehr

Vor dem Ersetzen von Details eine [Vollsicherung](../formats/backup-format.md#health-data-from-database-version-14) anlegen. Neuere Tageswerte können neben älteren Details stehen. Vor der [Rückgabe](daten.md#rückgabe-an-die-quell-app) die letzten enthaltenen Tage vergleichen. Die ursprüngliche App kann bei der Wiederherstellung ihren Bestand ersetzen.
