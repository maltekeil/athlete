# Health Connect in Athlete

## Alle Leserechte und Verlauf

Unter **Profil → Health Connect → Alle Leserechte anfragen und Verlauf laden** die gewünschten Freigaben im Android-Dialog bestätigen. Athlete fragt nur fehlende, auf dem Gerät verfügbare Leserechte für Körper, Ernährung, Schritte und ältere Daten an. Einzelne Rechte lassen sich weiterhin getrennt erteilen. Ohne Verlaufsrecht bleibt der Abruf auf 30 Kalendertage begrenzt.

Die Ansicht während des Einlesens geöffnet lassen. Die Zusammenfassung zeigt die Anzahl der Tage mit Daten pro Bereich. **Gesamten Verlauf aktualisieren** wiederholt den Abruf, etwa nach einer Übertragung aus Waistline Sync. Die Schrittzahlen bleiben außerhalb der Datenbank.

Bei bisher unkonfigurierten Messgrößen schlägt Athlete vorab die installierte Waistline-Sync-App und eine eindeutig installierte openScale-sync-Variante vor und verbindet sie bei Freigabe. Bereits gewählte Quellen, Wechseltermine, Dateien und Trennungen bleiben erhalten. Bei einem zu späten Startdatum die gewünschte Quelle auf **Ab der ersten Messung** setzen, die Auswirkung auf frühere Zuordnungen prüfen und den Verlauf neu laden.

## Schritte vom Smartphone anzeigen

1. **Auswertung → Schritte** öffnen. Derselbe Bildschirm ist unter **Profil → Health Connect → Schritte** erreichbar.
2. **Lesen von Schritten erlauben** antippen und die Freigabe in Android bestätigen. Auf unterstützten Geräten kann schon diese Freigabe die [Schrittaufzeichnung durch Android](https://support.google.com/android/answer/16786157?hl=de-de) starten.
3. Das Smartphone beim Gehen mitnehmen und nach ein paar Minuten **Aktualisieren** antippen. Bleibt die Anzeige leer, in Health Connect unter **Geräte → eigenes Smartphone** den Schreibzugriff für Schritte und unter **Gerätedaten ansehen** die Einträge prüfen. Über **Rechte in Health Connect** lässt sich das Leserecht prüfen oder entziehen.

Athlete zeigt heute und die sechs vorherigen Kalendertage in der aktuellen Gerätezeitzone. Mit Verlaufsrecht lässt sich der letzte Tag der angezeigten Woche wählen. Ein Strich steht für einen fehlenden Wert. Health Connect bildet die gemeinsame Tagessumme nach den eingestellten Quellenprioritäten. Die Summe kann deshalb von einem einzelnen Schrittzähler abweichen. Ältere Werte aus Stepsy werden nicht automatisch übernommen.

Die Abfrage läuft beim Öffnen, bei der Rückkehr zur Ansicht und beim Aktualisieren. Athlete zählt nicht selbst und speichert keine Kopie der Schritte in Datenbank, Vollsicherung oder Auswertungsbericht.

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

### Waistline automatisch synchronisieren

[Waistline Sync](https://github.com/maltekeil/waistline/releases/latest) ist ein getrennt installierbarer Fork mit eingebautem Sender. Für den laufenden Abgleich genügt diese eine App. Der veröffentlichte Connector 0.1.0 kann nur Dateien verarbeiten. Android [schützt das private Tagebuch](https://developer.android.com/training/data-storage/app-specific) der Original-App vor Zugriffen anderer Apps.

1. Waistline Sync im selben Android-Profil installieren. Das Tagebuch in dieser App führen. Wer bisherige Buchungen und Produkte behalten will, kann vor dem Aktivieren einmalig eine Sicherung der Original-App in **Waistline Sync** wiederherstellen. Die alte Installation bis zur Prüfung behalten. Bei einem neuen Tagebuch entfällt dieser Schritt.
2. In **Waistline Sync → Einstellungen → Health Connect** für alle bisherigen Tage **Gesamte Historie synchronisieren** wählen und Ernährung schreiben erlauben. Alternativ ein Startdatum wählen und **Automatisch synchronisieren** aktivieren. Beim Wechsel den letzten bereits über den alten Connector gesendeten Tag aussparen, damit andere Apps beide Quellen nicht addieren.
3. In **Athlete → Auswertung → Ernährung** die Quelle **Waistline Sync** und dieselbe Zeitzone wählen. Beim Wechsel dasselbe Startdatum einstellen. Nur Ernährung lesen erlauben. In Athlete 0.13.0 den Paketnamen `malteish.waistline.sync` unter **Weitere Quellen → Andere App** eintragen. Diese Version kennt die neue Quelle und ihre optionalen Feldmarkierungen noch nicht als Voreinstellung.
4. Eine Buchung in Waistline Sync speichern. Die App gleicht die Zufuhr direkt mit Health Connect ab. Korrekturen ersetzen die Tagessumme. Wird der Tag geleert oder im Tagebuch entfernt, verschwindet auch die von dieser App gesendete Summe. Das gilt auch bei Wiederherstellungen. Der letzte erfolgreiche Abgleich steht in den Health-Connect-Einstellungen von Waistline Sync. Ausschalten beendet den Abgleich und lässt bisherige Werte bestehen.

Beim erneuten Öffnen und zusätzlich über einen [periodischen Android-Auftrag](https://developer.android.com/reference/android/app/job/JobInfo.Builder#setPeriodic(long)) wird das Tagebuch erneut geprüft. Android kann den stündlichen Lauf verschieben. Auch vorausgeplante Tage gelangen erst ab ihrem Kalenderdatum in Health Connect. Nach einem erzwungenen Stopp die App wieder öffnen. Bei entzogenem Schreibrecht die Freigabe prüfen.

Athlete aktualisiert die Tageswerte beim Öffnen und bei der Rückkehr zur Auswertung. Die neue Fassung prüft bei durchgehend sichtbarer aktueller Ernährungsansicht mit Waistline Sync auch stündlich. **Auswertung → Gemeinsamer Tag** öffnet Training, Körper und Zufuhr nebeneinander. Unter den Tageswerten oder im Profil lässt sich zwischen kJ und kcal wählen. Die Umrechnung erfolgt mit 4,184 kJ je kcal.

### Bisheriger manueller Datenweg

Der eigenständige [Waistline Health Connect 0.1.0](https://github.com/maltekeil/waistline-health-connect/releases/tag/v0.1.0) verarbeitet die über **Settings → Import/Export → Share Backup File** geteilte Sicherung. Er benötigt nach jeder Änderung eine neue Datei und Bestätigung. In Athlete heißt diese Quelle **Waistline Health Connect · manuell**. Für bereits übertragene Zeiträume kann sie als frühere Quelle bestehen bleiben.

Ernährungswerte sind bisher erfasste Mengen. Ein einzelner Eintrag belegt keinen vollständigen Tag. Die Abdeckung bezieht sich auf den jeweiligen Nährstoff. Erkannte Teilsummen werden am Tageswert und am Schnitt markiert. Im Android-16-Versuch hat die Plattform bei mehreren fehlenden Feldern ebenfalls 0 gemeldet. Deshalb bleiben unbestätigte Nullangaben aus Health Connect leer. Wer auch absichtlich erfasste Nullen und die Kennzeichnung von Teilsummen benötigt, aktiviert in Waistline Sync oder im Connector **Nullwerte in Athlete unterscheiden**. Die optionale Abfrage liefert nur Feldmarkierungen für passende, bereits gelesene Summen. Alternativ in Athlete die Datei auswählen.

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

Entscheidung vom 21.12.2026 für den gemeinsamen Trainingstag. Athlete bleibt die Trainings-App. Die Erfassung in Waistline und openScale bleibt möglich. Beide Wege funktionieren unabhängig voneinander. Die Trainingslogik bleibt von Körper- und Ernährungseinträgen getrennt. Es gibt keine automatische Verrechnung mit Trainingsenergie. Der Abgleich ist lokal. Athlete liest Health Connect nur im Vordergrund. Waistline Sync darf auch im Hintergrund eigene Tagesmengen schreiben. Die Produktsuche von Waistline behält ihren Netzzugriff.

## Umsetzungsplan und Abnahme

1. **Waistline senden.** Seit dem 22.12.2026 ist die direkte Synchronisierung ab dem gewählten Stichtag der gewünschte Weg. Den Zugriff nach einem Prozessneustart, nach Korrekturen und bei Entzug der Freigabe prüfen. Für den früheren Dateiweg gilt weiterhin die Einzelbestätigung. Der eigenständige Android-Connector `waistline-health-connect` erhält die Datenbanksicherung von Waistline 3.11.1 (Schema 34) per Dateiauswahl oder Teilen. Nach Prüfung zeigt er eine Vorschau. Ausschließlich freigegebene Tagesmengen als NutritionRecord schreiben. Korrekturen mit derselben Tageskennung und höherer Versionsnummer senden. Für wegfallende Tage vor der Löschung der eigenen Datensätze eine gesonderte Entscheidung einholen. Ein abgebrochener Versuch muss wiederholbar sein.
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
