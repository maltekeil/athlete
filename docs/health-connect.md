# Health Connect in Athlete

## Vorhandene openScale-Daten ansehen

1. Im Android-Profil mit den vorhandenen Health-Connect-Daten **Auswertung → Körper** öffnen. Ist bereits eine Quelle eingerichtet, steht unten **Quelle wechseln** zur Verfügung.
2. Die App wählen, die in Health Connect am Gewicht steht. Bei openScale ist das meist **openScale sync** oder **openScale sync (OSS)**. Nur **Gewicht verbinden** und das Lesen des Gewichts erlauben. Die Waage bleibt wie bisher gekoppelt.
3. Oben auf den Namen der Messgröße tippen, um Körperfett, Körperwasser, fettfreie Masse, Knochenmasse oder Grundumsatz separat zu verbinden. Unter **Übersicht** lassen sich die Karten sortieren, anheften und ausblenden. Die Wahl gilt auch für den gemeinsamen Tag. Ausblenden ändert keine Berechtigung.
4. **Profil → Health Connect** zeigt die Verbindungen und die bisher verwendeten Quellen. Für längere Verläufe bei Bedarf **Ältere Daten lesen** erlauben, falls das Gerät diese Freigabe anbietet. Dann den gewünschten Zeitraum öffnen. Ohne diese Freigabe aktualisiert Athlete vorsichtshalber nur die letzten 30 Kalendertage. Das schützt ältere Kopien vor unvollständigen Antworten.

Bleibt die Ansicht leer, zuerst den Eintrag und die schreibende App in Health Connect prüfen. Verschiedene Android-Profile haben getrennte Daten. Eine andere App lässt sich über ihren Paketnamen auswählen. Ein Quellenwechsel gilt ab dem bestätigten Datum und ersetzt spätere Zuordnungen dieses Bereichs. Eine Datei mit denselben Werten erhöht den Durchschnitt nicht.

## Das Diagramm lesen

**Ein Punkt entspricht einem Kalendertag.** Zwei Wiegungen mit 80,0 und 81,0 kg ergeben 80,5 kg. Jede Wiegung ist unter dem Diagramm mit Zeit, Einheit, Quelle und Abrufstand einzeln sichtbar. Maßgeblich ist der lokale Kalendertag der eingestellten Zeitzone. Ein Tag mit Zeitumstellung zählt genauso wie jeder andere.

**Die Linie ist der gleitende 7-Tage-Schnitt.** Für einen Tag D zählen die vorhandenen Tagesmittel von D−6 bis D zu gleichen Teilen. Mindestens drei belegte Tage sind nötig. Ein leerer Tag liefert keinen Punkt und kann trotzdem einen Schnitt haben. Die Abdeckung steht beim Wert. Die Änderung zur Vorwoche ist die Differenz der Schnitte an D und D−7, bei Körperfett in Prozentpunkten. Für den linken Rand werden bis zu 13 Tage Vorlauf geladen. Erst die Anzeige rundet.

| Beispiel | Tagesmittel | Schnitt | Abdeckung |
|---|---:|---:|---:|
| Montag, zwei Wiegungen | 80,5 kg | – | 1 von 7 |
| Mittwoch | 79,5 kg | – | 2 von 7 |
| Donnerstag | 80,0 kg | 80,0 kg | 3 von 7 |
| Sonntag | 79,2 kg | 79,8 kg | 4 von 7 |
| Nächster Montag | – | 79,57 kg | 3 von 7 |
| Nächster Mittwoch | – | – | 2 von 7 |

Der Diagrammcursor trifft auch leere Tage. Alternativ Datum, Pfeile oder **Alle Tageswerte** verwenden. Der frei wählbare Zeitraum umfasst 1 bis 366 Tage. Die Kalenderwoche beginnt am Montag. Das persönliche Ziel gilt ab dem gewählten Tag bis zum optionalen Enddatum und erscheint gestrichelt. Beim Krafttraining kann das letzte gespeicherte Gewicht vor Beginn der Einheit mit Datum übernommen werden.

Körperwasser und fettfreie Masse werden in kg angezeigt. Die fettfreie Masse umfasst mehr als die Muskeln. Den Grundumsatz rechnet Athlete von Watt in kJ je Tag um. Für Energie ist kcal wählbar. Bei **Start → Wiegen und messen** lassen sich ohne Waage auch freie Stellen und Versuchsreihen festhalten. Pro Sitzung und Stelle zählt der Median der einbezogenen Versuche oder ein ausdrücklich gewählter Versuch. Die Rohwerte bleiben separat abrufbar.

## Ernährung und gemeinsamer Tag

1. Den unabhängigen Android-Connector [Waistline Health Connect](https://github.com/maltekeil/waistline-health-connect/releases/latest) installieren. In Waistline 3.11.1 **Settings → Import/Export → Share Backup File** öffnen und den Connector im Teilen-Menü auswählen. Alternativ die gespeicherte Datenbank-JSON öffnen.
2. Im Connector Zeitraum und Zeitzone prüfen. Erst nach Schreibfreigabe und ausdrücklicher Bestätigung gelangen Tagesmengen nach Health Connect. Nach Korrekturen die aktualisierte Sicherung wieder teilen. Bei verschobenen Buchungen beide Tage berücksichtigen. Löschungen ausgelassener oder geleerter Tage einzeln freigeben. Ein automatischer Zugriff auf das private Tagebuch findet nicht statt.
3. In Athlete unter **Auswertung → Ernährung** die Quelle **Waistline Health Connect** und die gleiche Zeitzone wählen. Ernährung lesen erlauben. Die kJ-Vorgabe lässt sich unter den Tageswerten oder im Profil ändern. Die Umrechnung erfolgt mit 4,184 kJ je kcal. Bei anderen Sendern deren Paket wählen.
4. **Auswertung → Gemeinsamer Tag** öffnet Training, Körper und Zufuhr nebeneinander im selben Kalender. Die Diagramme verwenden eine gemeinsame Tagesauswahl. Zusammenhänge kann man selbst prüfen. Es gibt keine automatische Verrechnung mit Trainingsenergie. Die Morgenmessung behält ihre eigene Ergebnisfreigabe.

Ernährungswerte sind bisher erfasste Mengen. Ein einzelner Eintrag belegt keinen vollständigen Tag. Die Abdeckung bezieht sich auf den jeweiligen Nährstoff. Erkannte Teilsummen werden am Tageswert und am Schnitt markiert. Im Android-16-Versuch hat die Plattform bei mehreren fehlenden Feldern ebenfalls 0 gemeldet. Deshalb bleiben unbestätigte Nullangaben aus Health Connect leer. Wer auch absichtlich erfasste Nullen und die Kennzeichnung von Teilsummen benötigt, aktiviert im Connector **Nullwerte in Athlete unterscheiden**. Die optionale Abfrage liefert nur Feldmarkierungen für passende, bereits gelesene Summen. Alternativ in Athlete die Datei auswählen.

Die [Tagessumme der Transfette](https://developer.android.com/reference/android/health/connect/datatypes/NutritionRecord#TRANS_FAT_TOTAL) ist ab Android 15 oder mit [Android-14-Erweiterung 10](https://developer.android.com/guide/sdk-extensions) verfügbar. Auf älteren Android-14-Ständen überspringt Athlete dieses Feld und liest die übrigen Summen weiter.

## Daten behalten und zurückgeben

Beim Öffnen der Auswertung liest Athlete die führenden Quellen im Vordergrund für den angezeigten Bereich inklusive Vorlauf und die letzten sieben Tage. Eine erfolgreiche leere Antwort entfernt einen früher gespeicherten Wert im abgefragten Bereich. Bei fehlender Freigabe oder einem Fehler bleibt die letzte Kopie mit Hinweis sichtbar. **Trennen** beendet den Abruf. Dabei lassen sich die lokalen Health-Connect-Kopien dieser Quelle und Messgröße entfernen. Die Originaldaten, Android-Berechtigungen und bestehende Sicherungen bleiben erhalten.

Unter **Profil → Daten und Sicherung → openScale und Waistline** funktionieren diese Wege auch ohne Health Connect.

| Auswahl | Übernahme | Rückgabe |
|---|---|---|
| Waistline, Tageswerte | Datenbank-JSON, Schema 34, bis 16 MiB. Nur enthaltene Tage aktualisieren. | Tages-CSV. Für die Rückgabe des Tagebuchs sind Details nötig. |
| Waistline, Details | Tagebuch, Produkte, Mahlzeiten, Rezepte und unterstützte Einstellungen. Zugangsdaten und externe Verbindungen sind ausgeschlossen. | JSON für Waistline 3.11.1 mit den übernommenen und bearbeiteten Daten. |
| openScale | Datenbank-ZIP mit Schema 20 bis 128 MiB. Ein Profil auswählen, zugehörige Bilder bis insgesamt 32 MiB. | ZIP für openScale 3.1.5, optional mit eigenen Versuchen. |

Ein erneuter Detailimport ersetzt nach Bestätigung den lokalen Detailbestand der gewählten App, einschließlich dortiger Bearbeitungen. Zuerst eine verschlüsselte [Vollsicherung](formats/backup-format.md#health-data-from-database-version-14) anlegen. Den Stand der Details mit dem letzten Mess- oder Tagebuchtag vergleichen. Neuere Summen allein enthalten keine Rezepte oder Einzelmessungen. Die Rückgabedateien und [CSV-Tabellen](formats/table-csv.md#health-tables) sind unverschlüsselt. Eine Wiederherstellung in der Ursprungs-App kann deren Daten ersetzen und über bereits aktive Synchronisierung auch Health Connect verändern. Zum Ausprobieren ein getrenntes Profil verwenden.

Der [Auswertungsbericht](formats/evaluation-format.md) enthält in der Voreinstellung keine dieser Zeitreihen. Bei Freigabe von Körper, Ernährung und optional Zielen berücksichtigt er nur den gewählten Zeitraum. Freie Messstellennamen, Einzelversuche und Lebensmitteldetails bleiben außerhalb des Berichts.

## Ziel und Grenzen

Entscheidung vom 21.12.2026 für den gemeinsamen Trainingstag. Athlete bleibt die Trainings-App. Die Erfassung in Waistline und openScale bleibt möglich. Beide Wege funktionieren unabhängig voneinander. Die Trainingslogik bleibt von Körper- und Ernährungseinträgen getrennt. Es gibt keine automatische Verrechnung mit Trainingsenergie. Die Apps benötigen weder Netz- noch Hintergrundzugriff auf Health Connect.

## Umsetzungsplan und Abnahme

1. **Waistline senden.** Der eigenständige Android-Connector `waistline-health-connect` erhält die Datenbanksicherung von Waistline 3.11.1 (Schema 34) per Dateiauswahl oder Teilen. Nach Prüfung zeigt er eine Vorschau. Ausschließlich freigegebene Tagesmengen als NutritionRecord schreiben. Korrekturen mit derselben Tageskennung und höherer Versionsnummer senden. Für wegfallende Tage vor der Löschung der eigenen Datensätze eine gesonderte Entscheidung einholen. Ein abgebrochener Versuch muss wiederholbar sein.
2. **Athlete lesen.** Unter Android 14 oder neuer die Plattform-API verwenden. Vor jedem Zugriff Verfügbarkeit und das einzelne Leserecht prüfen. Ernährung nur aggregiert, Körperwerte aus einzelnen Messungen. Je Bereich und Zeitraum eine führende Quelle samt Zeitzone. Eine andere Quelle darf Lücken nicht füllen. Beim Wechsel den betroffenen Zeitraum bestätigen. Alte Daten außerhalb des Lesefensters schützen.
3. **Gemeinsamen Tag anzeigen.** Geöffnete Tage und die letzte Woche im Vordergrund aktualisieren. Erfolgreich leere Antworten entfernen Werte, ein Fehler lässt den letzten Stand sichtbar. Training, Körperwerte und erfasste Zufuhr getrennt anzeigen. Gleitender Wochenschnitt ab drei Tagesmitteln, Abdeckung je Kennzahl. kJ als Voreinstellung, kcal wählbar. Tage ohne Daten, unvollständige Angaben und gemeldete Null unterscheiden.
4. **Ohne Dienst und für die Rückkehr.** Lokaler Weg über die Waistline-Datei, Tageswerte oder bereinigter Detailbestand. Für openScale 3.1.5 den gewählten Nutzer aus dem Datenbank-ZIP (Schema 20) abbilden. Die zugehörigen Rückexporte aus dem gesicherten Stand erzeugen. Eigene Messstellen und Versuche bleiben lokal. Eine Detaildatei darf Werte aus Health Connect nicht verdoppeln. Im Bericht für Dritte bleiben Körper und Ernährung standardmäßig aus.
5. **Nachweisen.** Dieselben künstlichen Tage in beiden Projekten prüfen. Korrektur, Verschiebung, Löschung, erneutes Einlesen, Zeitumstellung, doppelte Quelle, Rechteentzug, Datenbankmigration und Sicherung abdecken. APK-Berechtigungen prüfen. Auf einem Testprofil den Übergang in beide Richtungen erproben. Zielgerät, Waage und Android-Varianten getrennt abnehmen.

## Nachvollziehbare Prüfung

Am 21.12.2026 auf einem isolierten Android-16-Emulator (API 36.1 mit Google APIs, Zeitzone Europe/Berlin) mit erfundenen Daten geprüft. Auf dem Zieltelefon mit GrapheneOS und mit der physischen BF720 steht die Probe noch aus. Bestehende Messungen in Health Connect können direkt für die Ansicht verwendet werden. Die folgenden Importversuche gehören ausschließlich in ein leeres Testprofil.

1. Für eine unabhängige Probe aus der [Original-Schemadatei 20.json](https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/schemas/com.health.openscale.core.database.AppDatabase/20.json) ein ZIP erzeugen. Das Skript benötigt Python ab 3.11 mit SQLite-Serialisierung und prüft die Originaldatei. Ohne Datumsargument ist der letzte Montag der 21.12.2026. Mit `--reference JJJJ-MM-TT` lässt sich der Versuch in ein aktuelles Lesefenster verlegen.

   ```sh
   scripts/health-sample.py 20.json openScale-test-only.zip
   ```

2. In openScale 3.1.5 die Testdatenbank wiederherstellen und in openScale sync 0.6.5 nur das Profil **QA Alpha** nach Health Connect exportieren. Im Versuch kamen je elf Messungen für die sechs Körperbereiche an. Der letzte Tag hat nur für **QA Beta** einen Eintrag. 57 kg dürfen bei Alpha nicht erscheinen. Erst Gewicht, dann die weiteren Leserechte einzeln erteilen. Die Tabelle oben enthält die Sollwerte. Beim Rechteentzug blieben alle elf Gewichtsmessungen im Archiv. Die Anzeige wies auf das fehlende Leserecht hin.
3. Im eigenständigen Connector die Beispieldateien unter `samples` in der Reihenfolge `waistline_export.json`, `waistline_edit.json`, `waistline_delete.json` übertragen. Im Versuch wurden sechs Tage angelegt, dann der letzte Tag korrigiert und der vorletzte nach Freigabe geleert. Nach gesonderter Freigabe für den ausgelassenen Tag blieben vier Tage. Die Gewichtsreihe blieb unverändert. Die Dateien dienen der Summenprüfung. Für einen vollständigen Rückweg eine Datenbanksicherung der Original-App verwenden.
4. Die beiden Detailbestände in Athlete übernehmen. Gewicht ändern, eine Messung entfernen, drei Caliper-Versuche erfassen, eine Portion ändern, eine Buchung entfernen und eine weitere hinzufügen. Im Versuch waren nach der Vollwiederherstellung in der zweiten Installation 188 Werte, 253 Abrufstände, acht Quellenregeln und drei Detailbestände identisch. Android-Freigaben werden separat vergeben.
5. In der wiederhergestellten Installation beide Dateien ausgeben und in den Original-Apps öffnen. openScale akzeptierte das ZIP mit nur einem Profil. Im Test waren zehn ursprüngliche Messzeitpunkte und eine zusätzliche Versuchsreihe enthalten. Die Datenbank bewahrte auch 1,05 cm, obwohl die App für diesen Eintrag 1 cm zeigte. Anschließend übertrug openScale sync die Änderung und Löschung weiter. Der Schnitt am korrigierten Sonntag stieg auf 79,85 kg. Waistline akzeptierte die JSON. Die Übergabe aus dem Teilen-Menü an den Connector und die erneute Anzeige von 1.422,56 kJ und 20,4 g Eiweiß in Athlete gelangen.

Die [Rechentests](../core/health/src/test/kotlin/malteish/athlete/health) und [Android-Datenadaptertests](../app/src/test/kotlin/malteish/athlete/health) verwenden synthetische Eingaben. Die identischen Dateien `Waistline.kt` und `FieldQuality.kt` werden absichtlich in beiden unabhängigen Repositories geführt. Nach Änderungen mit `scripts/check-waistline-contract.sh /pfad/zu/waistline-health-connect` vergleichen. Beim Bauen ist der zweite Checkout entbehrlich.

## Grundlagen

- [Android HealthConnectManager](https://developer.android.com/reference/android/health/connect/HealthConnectManager), [Einrichtung und Rechte](https://developer.android.com/health-and-fitness/health-connect/get-started), [Herkunftsfilter und Zeitfenster](https://developer.android.com/health-and-fitness/health-connect/aggregate-data), [Abgleich und Versionen](https://developer.android.com/health-and-fitness/health-connect/sync-data).
- [Waistline 3.11.1](https://github.com/davidhealey/waistline/tree/28f540aa2130d08960bbbc698b107470773d01d2), [openScale 3.1.5](https://github.com/oliexdev/openScale/tree/30c30c3cbd0655453910a1f019640b9b328cc2fd) und [openScale sync 0.6.5](https://github.com/oliexdev/openScale-sync/tree/cb598284637ef310f7c3ea9f4905428673c292ab).
