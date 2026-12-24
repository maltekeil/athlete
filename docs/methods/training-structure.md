# Training teilen und verbinden · Version 1

In der Detailansicht eines abgeschlossenen Trainings unter **Weitere Optionen** die gewünschte Aktion wählen. Beim Teilen eine Grenze auswählen, beim Verbinden das vorherige oder nächste abgeschlossene Training. Erst die Bestätigung in der Vorschau speichert die Änderung. Wer eine vollständige Rückkehr zum Ausgangsstand braucht, sollte vorab eine Sicherung anlegen. Es gibt keine direkte Rücknahme.

## Zeit und Zugehörigkeit

Maßgeblich sind UTC-Millisekunden und die gespeicherte Zeitzone. Der lokale Starttag des jeweiligen Ergebnisses bestimmt dessen Trainingswoche. Pausen gehören zur verstrichenen Zeit. Die Übungszeit folgt der [gemeinsamen Trainingsuhr](../gemeinsames-training.md). Ein Pulsabschnitt zählt dabei nie als eigene Übung. Für ein Training oder eine Bewegung mit korrigiertem Ende muss die Zeitkorrektur vor dem Umbau zurückgenommen werden.

**Teilen.** Beide Seiten brauchen mindestens einen zählenden Satz oder eine Bewegung. Als Grenzen dienen der Abschluss eines Satzes, Anfang und Ende einer Bewegung, eine Runde oder das Fortsetzen einer Bewegung. Bei manuellen Krafteinheiten ohne Satzzeiten gibt man zusätzlich zur verstrichenen Dauer die Anzahl der gespeicherten Sätze für den ersten Teil an. Es gilt die Reihenfolge der Übungsliste einschließlich zurückgenommener Sätze. Die Vorschau zeigt die zählenden Sätze. Ein Dropsatz bleibt zusammen.

Ein Satz am Schnitt gehört zum ersten Teil. Eine Bewegung, die dort beginnt, gehört zum zweiten. Ein namentlich erfasstes Kraftzeitfenster darf der Schnitt nur berühren. Eine Pause kann an der Grenze in zwei Pausen zerfallen. Später eingetragene Sätze folgen ihrer Übung, bei unklarer Lage bleiben sie im ersten Teil. Der Erfassungszeitpunkt eines Nachtrags bleibt unverändert. Bei einer Übung auf beiden Seiten erhalten beide Einträge die Übungsnotiz und die Korrekturen zur Übung. Jeder Satz behält seine ID und seine eigene Korrekturgeschichte. Trainingsnotiz, Zusatzwerte und Anstrengung bleiben im ersten Teil. Die angeheftete Trainingsvorlage bleibt als Referenz für beide Teile erhalten.

**Verbinden.** Die App verarbeitet zwei zeitlich benachbarte Trainings vom früheren Beginn bis zum späteren Ende. Eine Überschneidung sperrt den Vorgang. Eine Lücke wird als Pause eingetragen. Die Einträge und Trainingsnotizen stehen in zeitlicher Reihenfolge der beiden Trainings. Gleich nummerierte Supersätze verschiedener Trainings bleiben getrennt. Bei älteren oder manuellen Krafttrainings ohne Einzelzeiten bleibt die bisherige Gesamtdauer als Kraftblock erhalten. Dieser trägt die Kennzeichnung `strength-block.v1/` in der ID. Die technische Verknüpfung zur ersten Übung des Blocks steht für den gesamten Block.

Die bisherigen Bewegungsaufnahmen behalten ihre Kennungen, Notizen und Messreihen. Auch zwei eigenständige Bewegungen ergeben ein gemeinsames Training mit zwei Abschnitten. Die bisherigen Belastungsbewertungen bleiben im Verlauf oder am Abschnitt. Für das verbundene Training kann eine neue Anstrengung angegeben werden. Unterschiedliche Körpergewichte, unvereinbare Vorlagen, zwei Sätze von Zusatzwerten oder zusammen mehr als 10 000 Zeichen Trainingsnotiz verhindern das Verbinden.

## Schnitt innerhalb einer Aufnahme

Für eine freie Bewegung kann man auch Minuten und Sekunden seit Trainingsbeginn einschließlich Pausen eingeben. Die Grenze muss in aktiver Zeit liegen, mit aktiver Zeit auf beiden Seiten. Dieselbe Regel schützt einen mitlaufenden Pulskanal. Pausierte Zeiten vor dem Fortsetzen bleiben im ersten Teil.

Die App verschiebt Ereignisse, Puls samt RR-Bytes und Positionsdaten anhand der Messzeit in die zweite Aufnahme. Die ursprünglichen Sequenznummern bleiben erhalten. Am Schnitt gehören Pulswerte bereits zum zweiten Teil. Bei identischen Zeitstempeln trennt für Ereignisse und Positionsdaten die Sequenznummer des Fortsetzens oder die Grenze nach der Rundenmarkierung. Zwei zusätzliche Ereignisse markieren Ende und Anfang mit `split.v1` und dem Wert −1 für die fehlende monotone Uhr. Die App berechnet beide Zusammenfassungen neu und bricht bei einer Änderung der Summe der aktiven Millisekunden ab. Die GPS-Auswertung beginnt am Schnitt neu. Eine Verbindungslinie über den Schnitt entfällt, die gefilterte Distanz kann sich ändern.

Manche Aufnahmen können nur als Ganzes verschoben werden. Dazu gehören Rohdateien für EKG oder Beschleunigung, H10-Speicherimporte, Intervallprogramme, Erholungsmessungen, Testquellen, Gerätedaten und nicht sicher teilbare Korrekturen wie eine Gesamtdistanz. Eine spätere Runde mit aufsummierter Strecke schließt frühere Schnitte aus. Eine Rundenmarke bleibt beim vorherigen Abschnitt. Ein oder mehrere ganze Abschnitte mit solchen Daten können weiterhin die Seite wechseln.

## Planzählung und Sicherung

In der Vorschau lässt sich entscheiden, welcher Teil die aktive Planzuordnung behält. Standard ist der erste. Beim anderen Teil erhält eine widerrufene Verknüpfung die Soll-Fassung als Kontext und verhindert eine zweite automatische Zählung. Eine bestehende automatische Wochenzuordnung wird vor dem Umbau festgehalten. Beim Verbinden wandern auch widerrufene Zuordnungen zum gemeinsamen Training. Bei zwei aktiven Zuordnungen bleiben beide Trainings mit ihren Soll-Fassungen unverändert, bis die Zuordnung im Plan geklärt ist.

Die Vorschau liest nur. Vor dem Speichern gleicht die App die beteiligten Trainings und Zuordnungen erneut mit der Vorschau ab. Veraltete Vorschauen und Konflikte führen zu keiner Änderung. Die Datenbank schreibt über `StoredWeekUpdater.change` die neuen Beziehungen, Zeitfenster und Zusammenfassungen und aktualisiert die betroffenen gespeicherten Wochen in derselben Transaktion. Für jeden Bezug zählen Art und ID zusammen. Das bestehende Sicherungsformat bleibt gültig.

## Rechenbeispiel mit Lücke

Ein Lauf von 17:00 bis 17:30 enthält fünf Minuten Pause. Das Krafttraining von 17:40 bis 18:00 hat 18 Minuten Satzzeit und zwei Minuten Wechsel. Nach dem Verbinden sind es 60 Minuten Gesamtdauer, 43 Minuten Übungszeit (25 + 18), 15 Minuten Pause (5 + 10) und zwei Minuten Wechsel. Ein Schnitt um 17:30 erhält die 43 Minuten Übungszeit. Der zweite Teil beginnt mit der zehnminütigen Pause.

Die synthetischen Room-Tests in [TrainingStructureTest](../../app/src/test/kotlin/malteish/athlete/plan/TrainingStructureTest.kt) behandeln unter anderem den Schnitt über Mitternacht, Puls und Positionsdaten, Übungswechsel, Plankonflikte, eine gespeicherte Woche und die Referenzprüfung der Sicherung.
