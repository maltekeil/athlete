# Gemeinsame Auswertung und Datenaustausch

[Gesamtkonzept](README.md) · [Datenquellen](health-connect.md) · [Anleitung für Import und Rückgabe](../health-connect.md#daten-behalten-und-zurückgeben)

## Was an einem Tag zusammengehört

Die gemeinsame Zeitachse ordnet Messungen, Ernährung und Training dem lokalen Kalendertag zu. Für die Auswertung gilt die gewählte Zeitzone. Eine Zeitumstellung ändert die Länge des Tages, jeder belegte Tag hat im Wochenschnitt dasselbe Gewicht.

| Beispiel | Auswertung |
|---|---|
| Zwei Wiegungen mit 80,0 und 81,0 kg | Das Tagesmittel beträgt 80,5 kg. Beide Messungen bleiben einzeln nachvollziehbar. |
| Drei Versuche an derselben Messstelle mit 10,0, 11,0 und 10,5 mm | Der Median der einbezogenen Versuche beträgt 10,5 mm. |
| Ein Lebensmittel ohne Eiweißangabe | Die bekannte Eiweißmenge ist eine Teilsumme. Der fehlende Wert bleibt unbekannt. |
| Ein Training und eine Mahlzeit am selben Tag | Die Mahlzeit gehört zur Tagesauswertung. Nur das Training kann eine Trainingsvorgabe erfüllen. |

Die [Diagrammanleitung](../health-connect.md#das-diagramm-lesen) erläutert Tagesmittel, gleitenden Schnitt und Vorwochenvergleich. Der [Ernährungsabgleich](../health-connect.md#ernährung-und-gemeinsamer-tag) beschreibt, wann sich fehlende Angaben von gemeldeten Nullen unterscheiden lassen.

## Rückgabe an die Quell-App

| Bestand in Athlete | Ausgabe | Was vorher zu prüfen ist |
|---|---|---|
| [openScale](koerper.md#geprüfte-quellformate-und-zielversionen) | Datenbank-ZIP für 3.1.5, Schema 20 | Gewähltes Profil, letzter Messzeitpunkt und Auswahl eigener Versuche |
| [Waistline](ernaehrung.md#welches-format-den-wechsel-trägt) mit Details | JSON für 3.11.1, Schema 34 | Letzter Tagebuchtag, Produktstände und Rezeptbezüge |
| Waistline mit Tageswerten | [Tages-CSV](../formats/table-csv.md#health-tables) | Zeitraum, Einheiten und Abdeckung je Nährstoff |

Die Rückgabedateien sind unverschlüsselt. Vor einer Wiederherstellung die Ziel-App separat sichern. Ein Test in einem getrennten Profil schützt den vorhandenen Bestand und vermeidet Änderungen durch eine aktive Synchronisierung.

Für einen Gerätewechsel mit Athlete ist das [Vollbackup](../formats/backup-format.md) vorgesehen. Es erhält auch die Zuordnungen innerhalb der App. Die [Auswertungsdatei](../formats/evaluation-format.md) dient der gezielten Weitergabe ausgewählter Ergebnisse.
