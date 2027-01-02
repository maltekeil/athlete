# Planherkunft und Wochenabschluss

Fassung 1 vom 24.12.2026 · [Planformat](../formats/plan-format.md) · [Soll-Ist als CSV](../formats/table-csv.md) · [Auswertungsdatei](../formats/evaluation-format.md)

## Plan kopieren

Im Plan und im Änderungsprotokoll der Kopie stehen Name, Plan-ID und Revision der unmittelbaren Quelle zum Zeitpunkt des Kopierens. Wird die Quelle später umbenannt oder gelöscht, bleiben diese Angaben erhalten. Bei einer Kopie einer Kopie ist der zuletzt gewählte Plan die Quelle.

Die Kopie beginnt mit einer eigenen ersten Revision und eigenen internen IDs. Die lokale erste Revision speichert die Herkunft als JSON mit dem Präfix `copy-v1:` in der für lokale Änderungen freien Spalte `document_identity`. Importbelege, Elternrevision und Inhaltsprüfsumme bleiben davon unabhängig. Die Herkunft gehört zur vollständigen Sicherung. Ein einzelner Planexport enthält weiterhin nur das Austauschformat. Bei älteren Kopien ohne Herkunft bleiben die Angaben leer.

## Soll und Wochenbilanz

1. Beim Start oder Zuordnen speichert die App den gewählten Termin am Training. Ein beendetes Training zählt für das Datum dieses Termins. Die laufende Woche vergleicht den Termin einschließlich Titel, Datum und Inhalt mit dem aktuellen Plan.
2. Der Abschluss liegt um Mitternacht nach dem letzten Wochentag in der Zeitzone des Plans. Die App speichert fällige Wochen vor der ersten Anzeige und liest beim Speichern der CSV den Stand erneut. Das gilt auch, wenn die Dateiauswahl über Mitternacht geöffnet war. Bei einer Auswahl werden Woche, Termindatum und Schlüssel erneut abgeglichen.
3. Für erledigte Termine hält die Woche fest, ob das gespeicherte Soll von der Fassung bei Wochenabschluss abwich. Auch ein bis dahin entfernter Termin zählt als Änderung. Änderungen an anderen Terminen oder erst nach Abschluss bleiben außer Betracht. Die Kennzeichnung trifft keine Aussage über die Trainingsleistung.
4. Bei einer späteren Zuordnung zeigt die Auswahl den gespeicherten Termin, auch nach Umbenennen, Verschieben oder Entfernen. Das Training erhält dessen Soll und Revision. Ein erst nachträglich für diese Woche angelegter Termin erhöht die Bilanz nicht. Bei einem vor Abschluss gestarteten und später beendeten Training bleibt das Soll vom Start erhalten. Lösen öffnet den gespeicherten Termin wieder. Ein Pausenmarker kann ihn dann als pausiert ausweisen.

Beispiel für einen Lauf am Mittwoch mit dem Titel „Tempo“. Wird der Titel am Freitag geändert, zeigen Wochenbilanz und CSV weiterhin „Tempo“ und kennzeichnen die Änderung. Erfolgt die Umbenennung erst am Montag der Folgewoche, bleibt die abgeschlossene Woche unverändert. Wird ein am Mittwoch offen gebliebener Termin später zugeordnet, gilt die Fassung bei Abschluss.

Ältere Wochen bleiben lesbar. Fehlt das Kennzeichen, wird die gespeicherte Abschlussrevision zum Vergleich herangezogen. Fehlt auch diese, bleibt die CSV-Zelle leer und die Anzeige weist auf den fehlenden Vergleich hin. Bereits angeheftete Soll-Fassungen werden nicht umgeschrieben. Bei früheren Zuordnungen kann deshalb der Titel am Training vom Titel in der Wochenbilanz abweichen. Wochentyp, Phase und numerische Wochenziele folgen weiterhin dem aktuellen Plan.

## Wochenvorgaben

Für die automatische Zählung eines beendeten Trainings ohne frühere Zuordnung müssen alle passenden Vorgaben zu genau einem Plan gehören. Gilt eine Vorgabe auch nur an einem Wochentag, bleibt die volle Wochenzahl maßgeblich. Eine bis Mittwoch gültige Vorgabe von zwei Läufen verlangt daher zwei Läufe. Sind sämtliche gültigen Tage pausiert, zählt der offene Rest als pausiert.

Die Regressionstests in `LocalEditsTest`, `QuotaTest` und `PlanStoreTest` verwenden künstliche Pläne, Trainingseinträge und Zeitpunkte.

## Fassungen von Trainingsvorlagen

Importierte und eigene Trainingsvorlagen haben eigene Fassungen mit ID, Zeitraum und Nachfolgerin, siehe [Frühere Fassungen](../gemeinsames-training.md#frühere-fassungen). Der Rückblick vergleicht sie mit derselben Rechnung wie Termine eines datierten Plans (`Compare.strength`). Für mehrere Trainings einer Fassung wird die geplante Satzzahl mit der Anzahl der Trainings multipliziert. Kommt eine Übung mehrmals im Plan vor, ist der geplante Wert je Satz der nach Sätzen gewichtete Durchschnitt. Ein Satz mit dem eigenen Körpergewicht ohne Zusatzlast zählt als 0 kg, wenn der Plan eine Zusatzlast nennt.

Die Regressionstests in `TemplateHistoryTest` verwenden künstliche Vorlagen und Trainings.
