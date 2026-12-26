# Athlete · Training bearbeiten, aufzeichnen und verstehen

Plan vom 24.12.2026 auf Basis von v0.20.0. Der Umfang ergibt sich aus den offenen Trainingsfunktionen im [Pflichtenheft](SPEC.md) und dem Wunsch, ein vergessenes Trainingsende zu korrigieren. Die folgenden Punkte sind Abnahmekriterien. Der tatsächliche Lieferstand wird getrennt dokumentiert.

## Bedienung

Das Beispiel für den kürzesten Weg ist eine auf zwölf Stunden angewachsene Einheit. In **Auswertung → Alle Trainings** das Training öffnen, **Zeit korrigieren** wählen, die Dauer auf zwei Stunden setzen, das neue Ende prüfen und speichern. Die Korrektur lässt sich zurücknehmen. Eine lange Dauer allein löst keine Änderung aus.

Die drei Reiter bleiben. Beim Sport stehen Ablesen, Rundenmarkierung und Pause im Vordergrund. Tabellen, Methoden und Dateiausgabe gehören in die Details. Eine leere Ansicht zeigt den nächsten möglichen Schritt oder den konkreten Grund für fehlende Werte. Die häufigsten Aktionen brauchen weder einen Langdruck noch eine Wischgeste. Bedienelemente tragen Text, die Rückmeldung funktioniert ohne Farberkennung. Texte und Zahlen sind auf Deutsch und Englisch prüfbar.

### Entscheidungen nach dem gemeinsamen Entwurfsabgleich

- Die Zeit lässt sich auch für einzelne Bewegungen prüfen. Der Start bleibt fest. Das Ende einer Aufzeichnung darf bis zum Original zurückgestellt werden. Nachgetragene Trainings ohne Sensordaten dürfen auch länger werden. Bei einem korrigierten Ende vor dem Weitertrainieren die Änderung zurücknehmen.
- Eine Planzuordnung zählt höchstens einmal. Wo zwei gebundene Trainings beim Verbinden um dieselbe Zuordnung konkurrieren, soll die Vorschau den Konflikt vor einer Änderung erklären. Die App darf keine Soll-Fassung stillschweigend entfernen.
- Im freien Training zählt eine bewusste Markierung als Runde. In Intervallen bilden Schritte die Abschnitte. Entriegeln muss ohne langes Drücken funktionieren.
- Beim Vergleich ist „vier Wochen und die vier davor“ ein änderbarer Einstieg. Beim Laufvergleich bestätigt der Nutzer zuerst die Vollständigkeit des Bezugszeitraums. Hinweise zur Trainingskombination bleiben freiwillig abrufbar.
- Die DFA-Kurve gehört zu den ausblendbaren Werten. Schnittpunkte werden nur bei einer geeigneten Rampe geschätzt. Pulszonen ändern sich nur, wenn der Nutzer sie daraus übernimmt (Beschluss vom 26.12.2026).

## Arbeitspakete und Abnahme

| Paket | Ablauf und sichtbares Ergebnis | Kritische Probe |
|---|---|---|
| Zeitkorrektur | Dauer oder Ende einer abgeschlossenen Einheit ändern, vorherige und neue Zeiten prüfen, zurücknehmen. | Kraft, Bewegung, Mischtraining und manuelle Eingabe. Über Mitternacht kürzen. Pausen, Sensorfenster, Last, Wochenwerte und Bericht folgen der Korrektur. Keine erfundenen oder gelöschten Messungen. |
| Teilen und Zusammenführen | An klar bezeichneten Grenzen mit Vorschau trennen oder zusammengehörige Trainings verbinden. | Sätze, Abschnitte, Notizen und Planbezüge bleiben nachvollziehbar. Kein doppeltes Zählen. Konflikte vor dem Schreiben erklären. |
| Ausdauer live | Runde direkt markieren. Weitere Ansichten für Verlauf, Runden und Schritte, bewusste Bediensperre mit sichtbarer Entriegelung. | Einhändig bedienbar, lange Laufzeit, Pause, Signalverlust und große Schrift. Bildschirm anlassen und Eingaben sperren sind unabhängig. |
| Strecke und Höhe | Tempo, Höhe, Anstieg und Runden im Trainingsverlauf ansehen. Luftdruck mit Zeitstempel erfassen, Quelle und Grenzen erklären. | Ohne Barometer oder GPS nutzbar. Pausen und Empfangslücken trennen. Keine Höhenmeter aus fehlenden Werten. |
| Intervalle | Je Abschnitt Zeit oder Strecke und auf Wunsch Pulszone oder Tempo vorgeben. Im laufenden Schritt Soll, Ist und nächster Wechsel. | Bestehende Zeitprogramme bleiben lesbar. Fehlende Distanzquelle erklären. Keine erfundenen Wechsel bei GPS-Ausfall. |
| DFA-α1 | In Tests eine Rampe aufzeichnen oder eine geeignete Live-Aufzeichnung auswerten. Kurve, Abschnitt, Datenqualität und experimentelle Schwellen getrennt zeigen. | Gegen unabhängig berechnete Referenzwerte testen. Kein Ergebnis für unklare Schnitte, zu viele Artefakte oder unbrauchbare Aufzeichnungen. Keine automatische Zonenänderung. |
| Planung | Freiwillige, befristete Belastungsgrenzen, Abweichungen und Hinweise für die Kombination von Kraft und Ausdauer. Bei Plankopien die Ursprungsfassung erhalten. | Eigene Vorgaben bleiben änderbar. Hinweise blockieren kein Training. Frühere Wochen und spätere Zuordnungen prüfen. |
| Laufumfang und Zusatzwerte | Laufdistanz mit dem längsten Lauf der vorherigen 30 Tage vergleichen. Sprungkontakte, Bergabmeter und Untergrund erfassen. | Bei fehlender Abdeckung keine Prozentzahl. Gehanteile ausschließen. Keine Risikoprognose. |
| Finden und vergleichen | Notizen an Tag, Einheit und Übung suchen. Zwei wählbare Zeiträume mit angegebenen Einheiten und Datenlücken vergleichen. | Korrekturen und gelöschte Werte beachten. Mischtraining einmal zählen. |
| Daten und Speicher | Aus Details in die Tabelle wechseln, Rohwerte, Filter und CSV passend zur Auswahl anbieten. RR, EKG und Beschleunigung einzeln ausgeben. Große Rohdateien getrennt vom Training entfernen. | Vor dem Löschen Inhalt und Folgen bestätigen. Abbruch verändert nichts. Große Dateien begrenzt im Speicher verarbeiten. Wiederherstellung prüfen. |
| Nachvollziehbarkeit | Direkt von der Kennzahl zur Erklärung. Deutsch-englisches Glossar mit Herkunft, Rechenweg, Eingaben, Grenzen und Methodenfassung. | Fachbegriff und Wert führen zur gleichen Erklärung. Alle Wege auch ohne Messpunkt zugänglich machen. |

## Quellen und Grenzen

Der [ursprüngliche DFA-Ansatz](https://pmc.ncbi.nlm.nih.gov/articles/PMC7845545/), die [Übersicht von 2024](https://pubmed.ncbi.nlm.nih.gov/39379776/) und eine [Untersuchung zum Stufentest auf dem Rad](https://pubmed.ncbi.nlm.nih.gov/41699863/) begründen die Trennung von berechnetem HRV-Schnittpunkt und individuell gemessener Laktatschwelle. Die App bezeichnet eine Schätzung als solche. Der interne Pulsspeicher des H10 liefert beim bisherigen Import keine RR-Reihe.

Für den Laufvergleich gilt die im Pflichtenheft definierte Regel. Die [Kohortenstudie zum Laufumfang](https://bjsm.bmj.com/content/59/17/1203) bildet den Hintergrund. Der Vergleich beschreibt den eigenen Umfang. Die [Android-Schnittstelle für Luftdruck](https://developer.android.com/reference/android/hardware/SensorManager#getAltitude(float,float)) liefert die Grundlage für relative Höhenänderungen.

Schlafprotokoll und die zuvor ausgeschlossenen Erweiterungen bleiben draußen. Die separate Arbeit an Körperdaten und Ernährung gehört nicht zu diesem Release.

## Qualität und Veröffentlichung

Berechnungen und Änderungen am Datenbestand mit synthetischen Beispielen und Regressionstests prüfen. Danach gemeinsam den vollständigen Ablauf vom alten Training bis zur korrigierten Anzeige sowie die neue Aufzeichnung, die Auswertung und die Sicherung prüfen. Befunde nach Auswirkung beheben und erneut prüfen. Offene Geräteprüfungen gesondert kennzeichnen. APKs entstehen ausschließlich über die [Release-Pipeline](RELEASING.md). Den veröffentlichten Download mit Prüfsumme, Signatur, Berechtigungen und Herkunft abgleichen.
