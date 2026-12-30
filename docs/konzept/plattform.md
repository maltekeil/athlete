# Train Libre im Vergleich mit Athlete

[Gesamtkonzept](README.md) · [Weitere Apps](vergleich.md) · [Training in Athlete](../gemeinsames-training.md) · [Datenaustausch in Athlete](../health-connect.md)

Der Vergleich vom 19. Dezember 2026 bezieht sich auf die unten genannten Versionen von Train Libre. Entscheidend für den Datenaustausch sind die Zuordnung zu einem Plan, der Erhalt einzelner Messungen und die Herkunft der Nährwerte.

Geprüft wurden [1.7.1](https://github.com/rfivesix/train-libre/releases/tag/v1.7.1) und [1.8.0-beta.2](https://github.com/rfivesix/train-libre/releases/tag/v1.8.0-beta.2). Der Vergleich stützt sich auf die beiden Quellstände, dokumentierte Abläufe, Tests im Repository und eigene Datenproben. Es gab keinen vollständigen Flutter-Build und keine Abnahme am Telefon. Die folgenden Codeverweise zeigen auf den Beta-Stand vom 18. Dezember.

## Lokale Daten und Netzverbindungen

**Für Training, Ernährung und Messungen braucht Train Libre weder ein Konto noch einen Server.** Die [Datenschutzerklärung](https://trainlibre.com/privacy.html#section2) und die geprüften Quellstände stimmen darin überein. In [1.7.1](https://github.com/rfivesix/train-libre/blob/eface44a4584a902f338f91b5b440f61b3392ac8/lib/data/drift_database.dart#L2546-L2556) und [1.8.0-beta.2](https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L2787-L2800) öffnet Drift die SQLite-Datei `app_hybrid.sqlite` im Anwendungsverzeichnis des Geräts. Dort liegen unter anderem [Routinen, Trainings und Sätze][log], [Lebensmittel und Tagebuch][meals] sowie [Körpermessungen][weight].

Der Name [`HybridId`][ids] beschreibt zwei Kennungen. SQLite vergibt eine fortlaufende interne Nummer. Die App erzeugt auf dem Gerät zusätzlich eine UUID. Spalten für Erstellung, Änderung und Löschung bereiten einen möglichen Abgleich vor. Zum Anlegen eines Eintrags muss kein Server eine ID zuteilen. Die [Roadmap][road] beschreibt Konto und selbst betreibbare Synchronisation als langfristige, freiwillige Optionen.

| Datenweg | Verhalten und Konsequenz |
|---|---|
| Kataloge | Die Android-App hat [Internetzugriff][manifest]. Beim Start prüft sie nach Ablauf des jeweiligen Intervalls den [Übungskatalog und bereits installierte Lebensmittelkataloge][updates]. Die [Suche und Barcode-Zuordnung](https://trainlibre.com/privacy.html#section4) laufen mit den heruntergeladenen Daten lokal. Ohne Netz fehlen neue Kataloge und Updates. |
| Persönliche Daten | [Nutzungsstatistik][stats] und die [automatische iCloud-Sicherung][icloud] sind standardmäßig aus. Je nach gewählter Funktion können KI-Anbieter, Apple Health, Health Connect und externe Sicherungsziele Daten erhalten. Die [Sicherung des Betriebssystems](https://developer.android.com/identity/data/autobackup) ist eine eigene Einstellung. |
| Variante ohne Internetzugriff | [Athlete entfernt die Internetberechtigung](../../app/src/main/AndroidManifest.xml). Für dieselbe Eigenschaft bei Train Libre wären unter anderem automatische Abrufe abzustellen und lokale Katalogdateien bereitzustellen. Das lokale Tagebuch könnte bleiben. Für einen Versuch reicht zunächst die [Netzwerksperre von GrapheneOS](https://grapheneos.org/features#network-permission-toggle). |

## Training, Messungen und Sicherung

**Training und Planung.** Das Modell hat [unveränderliche Revisionen, Aktivierungen und einzelne Terminergebnisse][plan], einschließlich des damaligen Inhalts einer Routine. [Wochenpläne oder Sequenzen von 1–14 Tagen][rules] erlauben einen aktiven Plan. Ein Termin bezieht sich auf eine Routine oder eine Pause. Der Status kann teilweise erfüllt sein. Besonders gut ist die explizite Entscheidung, ob eine Bearbeitung sofort oder im nächsten Durchlauf gilt. Das eignet sich als Vorbild für Athlete. Athletes [mehrphasiges Austauschformat](../formats/plan-format.md), zeitlich verschachtelte Bewegungsfolgen, flexible Wochenvorgaben neben datierten Einheiten und Zuordnungen über mehrere Pläne lassen sich damit nicht unmittelbar ausdrücken. Ein [Import von Satzhistorien aus CSV oder XLSX][imports] deckt diese Semantik nicht ab.

**Sensoren.** Train Libre hat [Cardio-Tabellen für Aktivitäten und JSON-Messreihen][cardio]. Im geprüften Android-Code fand sich keine entsprechende Live-Aufzeichnung für GPS, H10-Rohsignale oder BF720. Das [Manifest][manifest] sieht Health Connect und Internetzugang vor. Die automatische Initialisierung von PostHog ist abgeschaltet. Die App kann lokal arbeiten. Das unterscheidet sich von Athletes [explizit entfernter Internetberechtigung](../../app/src/main/AndroidManifest.xml). Das [HRV-Modul][hrv] liefert außerhalb von iOS den Zustand „unavailable“ und liest unter iOS SDNN. Athletes [standardisierte Morgenmessung](../methods/morning-measurement.md) erfasst RR-Abstände, berechnet unter anderem RMSSD und führt eine protokollgebundene Basislinie. Eine Übernahme von Pulswerten deckt diesen Ablauf nicht ab.

**Gewicht und freie Messungen.** Der [Eingabeeditor][editor] bietet 16 feste Messarten. In der [Datenbank][weight] können zwar weitere Typnamen stehen, aber es fehlen frei gepflegte Messstellen, Methoden, Reihenfolge und Einzelversuche. Zudem gibt es zwei verschiedene Trendlogiken. Die [Gewichtsansicht][ewma] glättet exponentiell. Die gemeinsame [Körper- und Ernährungsanalyse][window] nimmt den letzten Gewichtswert pro Tag, [interpoliert Zwischenwerte und mittelt um das gewählte Datum herum][fill]. Bei einem nachgetragenen Mittwoch kann sich so der angezeigte Montag ändern. Der [Wochenschnitt in Athlete](koerper.md#das-diagramm-mit-laufendem-wochendurchschnitt) umfasst für Montag die Tage vom vorherigen Dienstag bis einschließlich Montag. Mehrfachwiegungen bilden zunächst ein Tagesmittel. Fehlende Tage bleiben leer.

**Ernährung und Sicherung.** Besonders nützlich ist die Trennung zwischen aktuellem Katalog und archiviertem Produktstand. Die [Detailprüfung zur Waistline-Übernahme](ernaehrung.md#wie-gut-ersetzt-train-libre-die-ernährungserfassung) zeigt die verbleibenden Unterschiede einschließlich unterschiedlicher Rundung in den Tages- und Verlaufsberechnungen. [Train Libres Sicherung][backup] verpackt JSON und Bildvorschauen. Die Originalfotos verbleiben auf dem Gerät. Für Athletes Sicherungsziel müssten die Originale, alle Messversuche und die [Rohdatenströme](../formats/raw-stream-format.md) ebenfalls mitreisen.

**Pflege eines Forks.** Die [stabile Datenbank][v50] trägt die Schemaversion 50, [die Beta][v58] bereits 58. Der lokale Vergleich der beiden Tags zählt allein unter `lib`, `android` und `test` 371 geänderte Dateien, einschließlich generierter Dateien. Die Versionen ändern sich auch genau in den Bereichen, in die eine Erweiterung eingreifen würde. Das ist ein Hinweis auf laufenden Abstimmungsbedarf, keine Schätzung von Arbeitstagen. Eine kleine Erweiterung mit getrennter Datenquelle wäre wesentlich leichter nachzuführen als ein paralleles Plan-, Sensor- und Sicherungssystem.

## Lebensmittelkataloge

Die zwei veröffentlichten SQLite-Dateien lassen sich unabhängig vom Flutter-Code nutzen. Für die Prüfung wurden die SHA-256-Werte mit den jeweiligen Manifesten verglichen und die Dateien über die JVM-Variante des in Athlete verwendeten [AndroidX BundledSQLiteDriver 2.7.1](../../gradle/libs.versions.toml) schreibgeschützt abgefragt. Für beide meldete SQLite bei `quick_check` einwandfreie Datenbankstrukturen.

| Datenpaket | Geprüfter Inhalt | Konsequenz für Athlete |
|---|---|---|
| [BLS 4.0, Schema 4][bls] vom 02.12.2026 | 7.140 Lebensmittel, 985.320 Nährstoffzeilen, 830 Suchaliasnamen. 115.819 Zeilen ohne numerischen Wert, 213.181 mit expliziter Null. Rund 86 MiB entpackt. | Als eigene schreibgeschützte Datenquelle übernehmen. Aus `food_nutrients` Einheit, Originalkennzeichen wie `<LOQ`, Herkunft und Referenz bewahren. Ein Schlüssel wie `bls:C131000` ist eine Katalogkennung. |
| [Open Food Facts Deutschland][off] vom 15.12.2026 | 235.199 unterschiedliche Barcode-Schlüssel, davon 7.023 mit führender Null. Rund 108 MiB. Ein geprüfter Schlüssel mit führenden Nullen blieb bei der Suche als Text vollständig. | Optionales lokales Paket für Suche und Scan. Barcode als Zeichenkette erhalten. Treffer und Packungsgröße vor Übernahme zeigen. Die Eintragszahl sagt nichts über die persönliche Trefferquote aus. |

**Ein nachgewiesener Grenzfall.** Der Test führte die unveränderten Funktionen des [OFF-Konverters][extract] mit synthetischen Eingaben isoliert in Python aus. Ein fehlender Eiweißeintrag und die explizite Angabe 0 g lieferten dasselbe Ergebnis. Bei 5,3 g wurde der Wert korrekt übernommen. Aus dem fertigen Datensatz lässt sich die frühere Unterscheidung nicht zurückgewinnen. Deshalb Nullwerte aus dieser Quelle als ungeklärt anzeigen, sofern kein Originalwert oder bestätigtes Etikett vorliegt. Eine unvollständige Summe kenntlich machen. Eine verlässlich erfasste Null aus Waistline oder dem BLS bleibt eine Null.

Im geprüften Deutschland-Paket steht bei 19.002 Produkten für Eiweiß eine Null. Bei 35.828 Produkten hat mindestens einer der drei Werte Eiweiß, Kohlenhydrate oder Fett den Wert null. Darunter sind auch echte Nullen. Der Anteil tatsächlich fehlender Werte lässt sich daraus nicht bestimmen. Zudem [filtert der Katalogbau][offfilter] Produkte ohne positive Energie oder positive Makronährstoffsumme aus. Damit kann etwa ein Wasser mit korrekt angegebenen Nullen in allen vier Feldern fehlen. Unbekannte Barcodes sollten sich lokal ergänzen lassen.

<details>
<summary>Prüfsummen und Abfrage zum Nachvollziehen</summary>

Die SHA-256-Werte bezeichnen die entpackten SQLite-Dateien. Die Release-Kanäle liefern mit der Zeit neuere Fassungen.

- BLS 4.0 · `057a653f3780547a3d630bdd1a25e287d7810850b84ddd2ea337328b988aac2b`
- OFF Deutschland 202612150105 · `7fb7fd91bd4d4fa216cd0650c78ff8c42e3f304496c576d3e39e92c683664a67`

```sql
SELECT COUNT(DISTINCT barcode) AS barcodes,
       SUM(barcode LIKE '0%') AS leading_zero,
       SUM(protein = 0) AS zero_protein,
       SUM(protein = 0 OR carbs = 0 OR fat = 0) AS any_zero_macro
FROM products;
```

</details>

[plan]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L1037-L1081
[rules]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/documentation/features/manual_workout_plans.md
[imports]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/documentation/user_guide/importing_data.md
[cardio]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L543-L561
[manifest]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/android/app/src/main/AndroidManifest.xml#L1-L53
[hrv]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/features/pulse/data/hrv_repository.dart#L13-L89
[editor]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/features/profile/presentation/add_measurement_screen.dart#L38-L55
[weight]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L792-L804
[ewma]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/util/weight_smoothing_util.dart#L4-L36
[window]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/features/statistics/domain/body_nutrition_analytics_engine.dart#L598-L627
[fill]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/features/statistics/domain/body_nutrition_analytics_engine.dart#L192-L275
[backup]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/core/infrastructure/backup_archive.dart#L13-L39
[v50]: https://github.com/rfivesix/train-libre/blob/eface44a4584a902f338f91b5b440f61b3392ac8/lib/data/drift_database.dart#L1119
[v58]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L1178
[bls]: https://github.com/rfivesix/train-libre-bls-catalog/releases/tag/bls-foods-stable
[off]: https://github.com/rfivesix/train-libre/releases/tag/off-foods-de-stable
[extract]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/script/create_off_food_db.py#L719-L768
[offfilter]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/script/create_off_food_db.py#L873-L882
[ids]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L95-L110
[log]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L403-L480
[meals]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/data/drift_database.dart#L564-L687
[road]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/ROADMAP.md#L16-L19
[updates]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/core/infrastructure/basis_data_manager.dart#L753-L789
[stats]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/TELEMETRY.md#L17-L24
[icloud]: https://github.com/rfivesix/train-libre/blob/64ef2ca212173c41fc744ae685f60b2e30811f03/lib/core/infrastructure/icloud_sync_service.dart#L170-L180
