# Körpermessungen und openScale

[Gesamtkonzept](README.md) · [Einrichtung und Diagramme](../health-connect.md#vorhandene-openscale-daten-ansehen) · [Dateiübernahme](../health-connect.md#daten-behalten-und-zurückgeben)

Für den laufenden Abgleich kann die Waage mit openScale verbunden bleiben. Athlete liest die ausgewählten Messgrößen über Health Connect. Für die Übernahme eines Profils mit Bildern steht der Detailimport aus einer Datenbanksicherung zur Verfügung.

## Eigene Messungen und Caliper-Rohwerte

Unter **Start → Wiegen und messen** lassen sich auch ohne Waage mehrere Versuche pro Stelle erfassen. Für den Verlauf zählt der Median der einbezogenen Versuche oder ein ausdrücklich ausgewählter Einzelwert. Die Rohwerte bleiben abrufbar.

Beispiel für eine Messung mit einer Hautfaltenzange

| Stelle | Einzelversuche in mm | Für den Verlauf ausgewählt |
|---|---|---|
| Trizeps rechts | 10,0 · 11,0 · 10,5 | Median 10,5 mm |
| Bauch rechts | 16,0 · 15,0 · 15,5 | Median 15,5 mm |
| Unter dem Schulterblatt rechts | ausgelassen | Lücke |
| Oberschenkel rechts | 12,5 | Einzelwert 12,5 mm |

Bei älteren Daten ist die Messstelle entscheidend. openScale 3.1.5 speichert [drei nummerierte Längenfelder][caliper] in cm oder Zoll und [berechnet daraus][caliperCalc] einen Prozentwert. Die Nummer allein verrät die anatomische Stelle nicht. Für den Vergleich müssen Stelle, Seite, Verfahren und Einheit übereinstimmen. Eine Dicke von 1,25 cm entspricht 12,5 mm.

## Das Diagramm mit laufendem Wochendurchschnitt

Der Schnitt gewichtet die vorhandenen Tagesmittel der letzten sieben lokalen Kalendertage gleich. Mindestens drei Tage müssen belegt sein. Für den Vergleich mit der Vorwoche lädt Athlete [bis zu 13 Tage Vorlauf](../health-connect.md#das-diagramm-lesen).

**Rechenbeispiel mit Lücken.** Am Montag ergeben 80,0 und 81,0 kg zusammen 80,5 kg. Mittwoch sind es 79,5 kg, Donnerstag 80,0 kg und Sonntag 79,2 kg. Das ergibt am Sonntag **79,8 kg bei 4 von 7 Tagen**. Am folgenden Montag ohne Messung fällt der erste Montag heraus. Die Linie zeigt 79,57 kg bei 3 von 7 Tagen, der Tagespunkt fehlt. Ohne weitere Messung bleiben am Mittwoch nur zwei Tage und die Linie reißt ab.

## Geprüfte Quellformate und Zielversionen

Athlete verwendet für den Detailimport und die Rückgabe die Datenbanksicherung von **openScale 3.1.5, Room-Schema 20**. Die Tabelle zeigt, warum sich ältere Dateien und Messwert-Exporte davon unterscheiden.

| Referenz | Austausch pro Person | Datenbanksicherung |
|---|---|---|
| [2.5.4][csv2] | `dateTime` im Format `yyyy-MM-dd HH:mm` und `weight` sind Pflicht. Älteres `dd.MM.yyyy HH:mm` und `lbw` als Alias von `lbm` beim Lesen erkennen. [Feste Felder][fields2], Genauigkeit bis zur Minute. | [SQLite-Einzeldatei][restore2], [Schema 6][s6] mit `scaleUsers` und `scaleMeasurements`. Inaktive Einträge bleiben bei einer Rücksicherung inaktiv. |
| [3.0.3][csv303] | `DATE,TIME`, Standardfelder und eigene Anzeigenamen. Anzeigenamen können kollidieren. | ZIP mit `openScale.db`, [Schema 14][s14] mit Typenschlüssel `key`. |
| [3.1.4][csv314] | `DATE,TIME`, stabile Spalten aus Feldkennungen. Alternativ ZIP mit `measurements.csv` und `photos/`. | ZIP mit [Schema 18][s18], Feldkennung `identity`, ggf. `images/`. |
| [3.1.5][csv315] | `DATE,TIME,SOURCE`, danach sortierte Wertspalten. Messwert-ZIP mit JPEG-Dateien wie bei 3.1.4. | [ZIP mit Datenbank][restore315] im [Schema 20][s20], ggf. `openScale.db-wal`, `openScale.db-shm` und `images/`. Enthält Quelle, Kennzeichnung übernommener Werte, Felddefinitionen, Personen und Ziele. |

## Waagen und Wiederverwendung

### Beurer BF720

Die [Beurer BF720][beurer] hat laut [Gebrauchsanleitung, Seite 9][beurerManual] acht Benutzerprofile. Ohne offene App speichert die Waage bis zu 30 zugewiesene Messungen je Person. Bei einer aktiven Verbindung zur Hersteller-App werden neue Messungen laut Anleitung direkt übertragen, ohne zusätzliche Kopie auf der Waage. Deshalb vor dem ersten Verbindungsversuch mit Athlete prüfen, dass bestehende Messungen bereits in openScale gesichert sind. Beim direkten Empfang Daten sofort lokal vormerken, auch bei späterer Bestätigung des Profils.

| Funktion | Befund für openScale 3.1.5 und Konsequenz |
|---|---|
| Gerät erkennen | Der [Beurer-Treiber][bfDriver] ordnet „BF720“ demselben [Modellschlüssel][bfId] wie „BF105“ zu. Ein importierter [Herkunftswert][bfSource] `ble:beurer.bf105` kann also von der BF720 stammen. Den Schlüssel bewahren und das tatsächliche Modell getrennt erfassen. Keine Segmentmessungen aus der gemeinsamen Kennung ableiten. |
| Gewicht und Körperwerte | Das [Bluetooth-Profil][bfProfile] liefert über BLE-GATT getrennte Meldungen für Gewicht und Körperzusammensetzung. Die [aufgezeichneten BF720-Testfälle][bfCaptures] zeigen Gewicht allein sowie Gewicht mit Fett- und Muskelanteil, Körperwasser und Impedanz. Eine unvollständige Analyse darf das Gewicht nicht verwerfen. Ein leeres Analysepaket ergibt keine Nullmessung. |
| Herkunft der Kennzahlen | Der [Parser][bfParse] leitet fettfreie Masse und Knochenmasse ab und [rechnet Wassermasse in Prozent um][bfWater]. Originaleinheiten und Berechnungsweg bei direkter Messung festhalten. Einer von openScale übernommenen Prozentzahl keine erfundene Rohmessung zuordnen. |
| Person und Verbindung | [Profilauswahl und Freigabe][bfConsent] sowie ein Beurer-spezifischer Dienst ergänzen die standardisierten [Gewichts-][wss] und [Körperzusammensetzungsdienste][bcs]. Den vorhandenen Benutzerplatz explizit zuordnen. Bei unklarer Zuordnung nachfragen. Profile und Gerätedaten niemals automatisch ändern oder löschen. Zugangscodes bleiben außerhalb von Export und Protokollen. |
| Speicher | Die [openScale-Geräteliste][devices] nennt bei BF105/720 Live-Gewicht, Körperwerte, Zeit, Benutzerabgleich und Batterie. Der [Treiber][bfId] deklariert hier keinen eigenen Historienabruf. Ein automatisches Nachsenden gespeicherter Messungen durch die Waage bei Verbindung ist gesondert am Gerät zu prüfen. Aus dem Handbuch ergibt sich keine Zusage für Fremd-Apps. |

[csv2]: https://github.com/oliexdev/openScale/blob/8e55baf73286090c81f389b074200242c79cb3a5/android_app/app/src/main/java/com/health/openscale/core/utils/CsvHelper.java
[fields2]: https://github.com/oliexdev/openScale/blob/8e55baf73286090c81f389b074200242c79cb3a5/android_app/app/src/main/java/com/health/openscale/core/datatypes/ScaleMeasurement.java#L34-L106
[restore2]: https://github.com/oliexdev/openScale/blob/8e55baf73286090c81f389b074200242c79cb3a5/android_app/app/src/main/java/com/health/openscale/core/OpenScale.java#L463-L503
[s6]: https://github.com/oliexdev/openScale/blob/8e55baf73286090c81f389b074200242c79cb3a5/android_app/app/schemas/com.health.openscale.core.database.AppDatabase/6.json
[csv303]: https://github.com/oliexdev/openScale/blob/adb2b67cdce350d9299b56c0c6936cfe3dd64c4a/android_app/app/src/main/java/com/health/openscale/core/usecase/ImportExportUseCases.kt#L98-L183
[s14]: https://github.com/oliexdev/openScale/blob/adb2b67cdce350d9299b56c0c6936cfe3dd64c4a/android_app/app/schemas/com.health.openscale.core.database.AppDatabase/14.json
[csv314]: https://github.com/oliexdev/openScale/blob/35a67c7eea706d0c0cbd6a48b98f7b352960d0a1/android_app/app/src/main/java/com/health/openscale/core/usecase/ImportExportUseCases.kt#L116-L256
[s18]: https://github.com/oliexdev/openScale/blob/35a67c7eea706d0c0cbd6a48b98f7b352960d0a1/android_app/app/schemas/com.health.openscale.core.database.AppDatabase/18.json
[csv315]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/usecase/ImportExportUseCases.kt#L140-L301
[restore315]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/usecase/BackupRestoreUseCases.kt#L60-L155
[s20]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/schemas/com.health.openscale.core.database.AppDatabase/20.json
[devices]: https://github.com/oliexdev/openScale/wiki/Supported-scales-in-openScale
[wss]: https://www.bluetooth.com/specifications/specs/weight-scale-service-1-0-1/
[bcs]: https://www.bluetooth.com/specifications/specs/body-composition-service-bcs/
[caliper]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/data/MeasurementType.kt#L255-L262
[caliperCalc]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/service/DerivedValuesCalculator.kt#L333-L395
[beurer]: https://www.beurer.com/de/p/74938/
[beurerManual]: https://res.cloudinary.com/beurer/image/upload/v1787031377/stibo-live/74938_BF720_2026-07-31_08_IM1_BEU.pdf#page=9
[bfDriver]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardBeurerSanitasHandler.kt#L107-L190
[bfId]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardBeurerSanitasHandler.kt#L448-L489
[bfSource]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/service/BleConnector.kt#L436-L468
[bfProfile]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardWeightProfileHandler.kt#L36-L90
[bfCaptures]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/test/java/com/health/openscale/core/bluetooth/scales/StandardWeightProfileHandlerTest.kt#L113-L133
[bfParse]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardWeightProfileHandler.kt#L311-L445
[bfWater]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardWeightProfileHandler.kt#L156-L166
[bfConsent]: https://github.com/oliexdev/openScale/blob/30c30c3cbd0655453910a1f019640b9b328cc2fd/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/StandardWeightProfileHandler.kt#L631-L681
