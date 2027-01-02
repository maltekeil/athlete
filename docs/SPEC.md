# Athlete – Spezifikation v0.8 (Entwurf zur gemeinsamen Verfeinerung)

Stand vom 30.12.2026 · Entwurf. v0.8 zieht die Morgenmessung aus Etappe 6 vor (3.11, 11). Der [Umsetzungsplan für die Trainingsfunktionen](training-umsetzungsplan.md) ergänzt die Bedienabläufe und Abnahmekriterien.

Der [Ausbau für Bedienung, Körper und Ernährung](konzept/README.md) ist in Abschnitt 3.12 beschrieben. Die [Anleitung zu Health Connect und Dateien](health-connect.md) dokumentiert die verfügbaren Funktionen.

**Beschlossen:** Name „Athlete“, App-ID `malteish.athlete` (Nightly: `malteish.athlete.nightly`), Repository-Name `athlete`, MIT-Lizenz, natives Kotlin mit Compose, Kraft vor Planung, Karte über OsmAnd, Code und Entwicklerdoku auf Englisch, Vorrang für Training und Trainingspläne vor Erholungs- und HRV-Auswertung (Ausnahme: die Morgenmessung wird auf Wunsch vorgezogen und parallel zu Etappe 1 gebaut), dunkles Design als Standard, Anbindung des H10 über das Polar-SDK mit Speicherung der Rohdaten, Freitextnotizen statt strukturierter Beschwerde-Abfragen (die Morgenmessung hat zusätzlich eine einfache 5-Punkte-Skala zum Befinden, Beschluss vom 2026-12-13), RIR standardmäßig ausgeblendet, Import und Export von Kraftdaten ab Etappe 2, kein FIT.

**Grundlagen:** sieben Rechercheberichte in [`docs/research/`](research/) und zwei unabhängige Reviewrunden in [`docs/review/`](review/). v0.4 arbeitet die 27 Befunde der ersten Runde ein, v0.5 die zwölf der Nachprüfung; die Zuordnung steht in [`01-antwort.md`](review/01-antwort.md) und [`02-antwort.md`](review/02-antwort.md).

Kennzeichnung: **[MVP]** Etappen 0–3, die erste vollständig nutzbare Version · **[Ausbau]** Etappe 4 · **[Zugabe]** Etappe 6, optional · **[Nicht]** bewusst ausgeschlossen.

---

## 1. Vision und Leitprinzipien

Ein Trainingsbegleiter für Android, der Kraft- und Ausdauertraining in *einer* App aufzeichnet und das Training nach einem Plan begleitet. Der Kernablauf lautet:

> **Plan importieren → heute trainieren → Abweichung festhalten → Plan fortschreiben.**

1. **Lokal.** Keine Cloud, kein Konto. Daten bleiben im App-Speicher, bis der Nutzer sie ausdrücklich übergibt (Export, Backup-Ordner, Teilen). Die App braucht derzeit kein Internet und fordert die Berechtigung deshalb nicht an; das ist kein Dogma.
2. **Aufgezeichnetes bleibt erhalten.** Empfangene Sensordaten und eingegebene Sätze werden nie überschrieben. Korrekturen liegen als eigene Schicht darüber und sind rücknehmbar. Nur ausdrückliches Löschen entfernt Daten endgültig.
3. **Nachrechenbar.** Jede abgeleitete Zahl nennt Formel, Parameter, Eingangsdaten und Version und lässt sich daraus neu berechnen.
4. **Ehrliche Zahlen.** Jede Kennzahl zeigt ihre Herkunft (gemessen, berechnet, geschätzt). Wo kein individueller Fehler bekannt ist, steht das dort in einem Satz, statt ein Fehlerband zu erfinden. Kein Gesamt-Score, keine Ampel für Verletzung oder Erholung.
5. **Werkzeug, kein Coach.** Die App macht Pläne anlegbar, anpassbar und überprüfbar. Planinhalte und ihre Bewertung entstehen außerhalb. Die App gibt keine medizinischen Aussagen.
6. **Einfach bedienbar, ohne zu verstecken.** Der häufigste Schritt braucht einen Tipp. Jede Zahl ist antippbar und führt zu Rohwert, Formel und Quelle. Nichts wird vereinfacht, indem es weggelassen wird.
7. **Zusammenstecken statt nachbauen.** Karten in OsmAnd, Planerstellung mit KI-Assistent oder Texteditor, Ordner-Synchronisation mit Syncthing. Angebunden wird über offene Dateiformate und Android-Intents.

## 2. Zielgruppe und Referenz-Anwendungsfall

Technisch versierte Freizeitsportler mit Brustgurt. Leitbeispiel für die Auslegung: kraftsporterfahrene Person, Wiedereinstieg ins Laufen nach einer Verletzung, Fernziel ein langer Hindernislauf in rund zehn Monaten. Daraus folgen die Schwerpunkte:

- Training nach **Phasen** und **Fähigkeiten**
- **Langzeitziele** mit Meilensteinen und Ausweichzielen
- **Belastung nachvollziehbar machen**, statt Risiko vorherzusagen
- **Geh-Lauf-Intervalle**, Indoor-Einheiten ohne GPS, Alternativtraining

Zielsystem: Pixel 8 Pro mit GrapheneOS, Polar H10. Andere Android-Geräte sollen funktionieren, werden aber nicht aktiv getestet. Vorerst ist nur der H10 vorgesehen.

## 3. Funktionsumfang

### 3.1 Ausdauer aufzeichnen

- **[MVP]** Sportarten Laufen, Gehen/Wandern, Radfahren, Inlineskaten, freies Cardio; jeweils outdoor (mit Standort) oder indoor (ohne Standort, Distanz nachtragbar). Indoor fordert keine Standortfreigabe an.
- **[MVP]** **Eigene Aktivitäten** (Entscheidung 2026-12-30): Was sonst zum Leben gehört, etwa Klettern, Schwimmen, Sauna oder Bauarbeit, bekommt einen eigenen Namen und steht gleichberechtigt neben den eingebauten Sportarten, in Auswahl, Aufzeichnung, Nachtrag, Kalender, Suche und Auswertung. Der Schalter **Zählt als Training** gilt je Aktivität. Ist er aus, bleibt der Eintrag in Kalender und Verlauf, geht aber nicht in Trainingszahl, Belastung, Ziele und Wochenvorgaben ein. Trägt eine eigene Übung denselben Namen, sind beide dieselbe Aktivität: Ihre Sätze gelten nicht als Kraft. Ein Training zählt nur dann als Kraft, wenn es andere Übungen enthält oder gar keine Übungen notiert sind.
- **[MVP]** Erfasst werden Herzfrequenz, RR-Intervalle, EKG und Beschleunigung des Gurts (siehe [5.1](#51-brustgurt)), Standortfixes, Luftdruck, Runden, Pausen, Schrittwechsel und Empfangslücken.
- **[MVP]** Strukturierte Einheiten als Schrittfolge mit Dauer und Wiederholungen, angesagt per Sprache, Vibration und Anzeige. Jeder Schritt trägt eine Bewegungsart (Gehen, Laufen, …), damit Lauf- und Gehanteile getrennt zählbar sind. Damit sind Geh-Lauf-Intervalle abgedeckt. Zeitintervalle funktionieren auch indoor ohne Gurt und bei gesperrtem Display. **[Ausbau]** Schritte nach Distanz und Ziele nach HF-Bereich oder Tempo.
- **[MVP]** Zusage bei Abbruch: Siehe [Abschnitt 5.2](#52-aufzeichnungsdienst-und-zusagen).
- **[MVP]** Nach der Einheit: Belastungsempfinden (0–10 mit beschrifteten Ankern, nachtragbar) und eine Freitextnotiz.
- **[MVP]** Zusammenfassung: Bewegungszeit, verstrichene Zeit, Zeit mit gültiger Herzfrequenz, Distanz, Tempo, Anstieg, HF-Verlauf, Runden und Schritte. Lücken bleiben als Lücken sichtbar.
- **[MVP]** „In OsmAnd anzeigen“ und GPX-Export; ohne OsmAnd zeigt die App die Streckenlinie ohne Kartenhintergrund.
- **[Ausbau]** Zeit in Bereichen, Verhältnis Geschwindigkeit zu Herzfrequenz, Drift, Erholungspuls (Definitionen in [3.9](#39-tests-zonen-und-last-ausbau)).

### 3.2 Kraft aufzeichnen

- **[MVP]** Satzweises Protokoll: Übung, Last, Wiederholungen. Satzeigenschaften sind kombinierbar (Aufwärmen, Drop, „Bis zum Versagen“). Die Markierung gilt für muskuläres oder technisches Versagen im jeweiligen Satz. Allgemeine Müdigkeit allein genügt dafür nicht. In der Eingabe und im Protokoll gilt dieselbe Bezeichnung. Supersätze sind eine Gruppierung.
- **[MVP]** **Freitextnotiz an jeder Übung** (und an der Einheit), während des Trainings mit einem Tipp erreichbar. Die Notiz vom letzten Mal steht beim nächsten Training an derselben Übung. Das ist der Ort für alles, was sich nicht in Zahlen fassen lässt: Ausführung, Tagesform, Beschwerden.
- **[MVP]** „Wiederholungen in Reserve“ (RIR) ist standardmäßig ausgeblendet, weil die Selbsteinschätzung unzuverlässig ist. Wer es will, schaltet die Spalte in den Einstellungen ein; keine Kennzahl setzt RIR voraus.
- **[MVP]** Jede Übung hat ein Messprofil, das die Eingabefelder bestimmt: Gewicht×Wdh., Körpergewicht (mit Zusatzlast oder Unterstützung), nur Wdh., Zeit, Gewicht×Zeit, Körpergewicht×Zeit (Hängen und Stütz, mit Zusatzlast oder Unterstützung; Entscheidung 2027-01-02), Distanz×Gewicht, Distanz×Zeit, Gerätestufe (ordinal, wird nie in kg umgerechnet), Versuche mit bester Zeit für Fertigkeiten wie den Handstand (Entscheidung 2026-12-30). Die Lastkonvention (je Hantel oder gesamt) gehört zur Übung.
- **[MVP]** Übungskatalog mit eigenen Texten unter MIT-Lizenz plus eigene Übungen und Varianten. Vergleiche („letztes Mal“, Bestleistung) gelten je Variante und Gerät.
  - **Familien** (2026-12-30): Varianten stehen in Auswahl und Übungsliste unter ihrer Grundübung und lassen sich aufklappen. Die mitgelieferten Übungen haben genau eine Ebene. Die Übungsseite zeigt die Geschwister mit letztem Datum und Bestwert.
  - **Kategorien** (2026-12-30): Kraft, Fertigkeiten, Balance und Beweglichkeit, Ausdauer, Wellness. Sie ordnen und filtern, ändern aber nichts daran, wie Sätze erfasst oder gezählt werden.
  - **Muskelgruppen** (2026-12-30): 22 statt 12, etwa vordere, seitliche und hintere Schulter getrennt. Ältere Daten mit den groben Gruppen bleiben lesbar. Ausdauergeräte und Wellness haben keine Muskelgruppen.
  - **Fertigkeiten** (2026-12-30): Handstand, Muscle-up, Planche, Hebel, L-Sitz und weitere stehen als Stufenfolge auf einer eigenen Seite, je Stufe mit dem ersten Eintrag und dem Bestwert. Die Reihenfolge ist Orientierung, keine Vorgabe. Eine eigene Übung, die Variante einer Stufe ist, steht hinter dieser Stufe.
  - **Zusammenführen** (2026-12-30): Eine eigene Übung lässt sich dauerhaft in eine andere überführen, mit Sätzen, Korrekturen, Vorlagen, Abläufen und Varianten. Möglich ist das nur, wenn Messwerte und Lastkonvention ihre Bedeutung behalten. Sieht ein Plan die Übung ab heute noch vor, wird nichts verändert. Die alte Übung bleibt archiviert, damit ältere Exporte und Planwochen lesbar sind.
  - **Sauna und Eisbaden** (2026-12-30) sind mitgelieferte Zeitübungen. Sie zählen weder als Kraft noch als Training, solange keine eigene Aktivität gleichen Namens das anders festlegt.
- **[MVP]** Vorlagen. Frühere Werte bleiben zum Vergleich sichtbar. Für den ersten Satz schlägt die App bei eigenen Vorlagen die Werte aus dem letzten vergleichbaren Training vor, ohne Verlauf die der Vorlage. Bei einem importierten Trainerplan haben dessen Vorgaben Vorrang (2027-01-02). Was er offen lässt, kommt vom letzten Mal; fehlendes Zusatzgewicht bei Körpergewichtsübungen heißt ohne Gewicht. Ab dem zweiten Satz übernimmt sie beides aus dem letzten zählenden Satz dieser Übung in der laufenden Einheit. Das gilt auch nach dem Wechsel zu einer anderen Übung und zurück, bei einer manuellen Senkung und bei bewusst leerem Zusatzgewicht. Nur ausdrücklich übernommene offene Sätze behalten ihre Einzelwerte (Abschnitt 6). Zeit- und Streckenvorgaben eines Trainerplans gelten für jeden Satz.
- **Vorgabe im Training (2027-01-02).** Jede Übung aus einer Vorlage zeigt auf ihrer Karte die Vorgabe mit Sätzen, Messwerten und Last, aufgeklappt auch den Hinweis daraus. Er bleibt von der eigenen Übungsnotiz getrennt. Ein wiederholtes Training hat keine Vorgabe, nur Vergleichswerte.
- **Fassungen von Vorlagen (Entscheidung 2027-01-02).** Ein Plan wird nie nachträglich verändert. Jede Fassung hat eine eigene ID und ihren Zeitraum. Ein Import legt immer einen neuen Eintrag an. Auf Wunsch folgt er als neue Fassung auf die Vorlage gleichen Namens: Die bisherige wandert unverändert mit Enddatum ins Archiv und kennt ihre Nachfolgerin. Wird eine Vorlage in der App geändert, nach der schon trainiert wurde, entsteht ebenfalls eine neue Fassung, vorher wird sie direkt geändert. Löschen nimmt eine trainierte Fassung nur aus der Liste. Das Training speichert zur Inhaltskopie die ID seiner Fassung. Tage sind Termine und gehören nicht zum Inhalt. Nur das Zusammenführen von Übungen schreibt Verweise um, nie Sätze, Lasten oder Wiederholungen. Vorlagen von vor dieser Entscheidung gelten als trainiert, fehlende Zuordnungen werden nicht geraten.
- **Rückblick auf Vorlagen (Entscheidung 2027-01-02).** Zu jeder Vorlage sind die Fassungen mit Zeitraum und Änderungen sichtbar, dazu Plan gegen Training je Training und über den Zeitraum einer Fassung: gemachte, ausgelassene und zusätzliche Übungen, Sätze, Wiederholungen, Dauer, Strecke und Last, bei Bewegungen die Zeit. Neutral formuliert, ohne Bewertung. Maßstab ist immer die Fassung vom Trainingsbeginn. Trainings ohne angeheftetes Ziel heißen „Ohne Plan“, nichts wird rekonstruiert. Der Trainer-Export kann Ziel und Fassung je Training enthalten, freiwillig wie jede andere Freigabe. Die Rechnung ist dieselbe wie beim Soll-Ist datierter Pläne.
- **Früheres Training wiederholen** (2026-12-16, erweitert am 23.12.2026). Start bietet das zuletzt beendete Training mit einem Tipp erneut an, einschließlich seiner Bewegungen. Jedes ältere öffnet man aus der Trainingsliste und startet es dort erneut. Die neue Einheit enthält alle Übungen der gewählten Einheit samt Supersätzen, auch die ohne Satz (2026-12-26), und die ausgeführten Bewegungen. Nur wer eine Übung entfernt, nimmt sie aus der nächsten Runde. Die korrigierten Werte der gewählten Einheit dienen zum Vergleich und als Startwerte. Auch hier gelten anschließend die heutigen Gewichte und Wiederholungen. Bestätigt wird jeder Satz neu. Das beendete Training steht seinerseits als Vorlage zur Verfügung.
- **[MVP] Satzprotokoll ohne Zeitvorgabe (20.12.2026).** Regelmäßiges Training und nachvollziehbare Gewichte, Wiederholungen und Sätze haben Vorrang vor sekundengenauer Protokollierung. Mehrere bereits ausgeführte Sätze dürfen direkt nacheinander eingetragen werden. Die Bestätigung dokumentiert den Eingabezeitpunkt. Beginn, Ende und tatsächliche Pause zwischen Sätzen bleiben unbekannt. Aus Bestätigungsabständen dürfen keine Satzpausen, Erholungsgrade oder Empfehlungen abgeleitet werden. Die Uhr bleibt in der Trainingsansicht als freiwillige Orientierung für zeitsparendes Training sichtbar. Sie zeigt die Zeit seit der letzten Satzbestätigung, getrennt je Übung. Ein fester Zielwert ist nicht vorgegeben. Es gibt keine Pflicht, einen Timer zu starten oder auf eine Freigabe zu warten.
- **[MVP]** Bei Übungen mit Körpergewicht wird das zeitlich passende Körpergewicht mit Quelle gespeichert.
- **[MVP]** Kennzahlen:
  - *Bestleistungen je Wiederholungszahl:* höchste Last für 1, 2, 3 … Wiederholungen und meiste Wiederholungen je Last. Das sind gemessene Werte; sie zeigen Fortschritt über verschiedene Wiederholungsbereiche, ohne etwas hochzurechnen.
  - *Arbeitssätze* je Muskelgruppe und Woche als reine Zählung: alle Sätze außer Aufwärmsätzen. Ein Satz mit angehängten Drop-Teilen zählt einmal. Direkte und indirekte Beteiligung stehen nebeneinander, ohne Zielband. Die Zahl sagt nichts über die Härte der Sätze.
  - *Bestleistungen* je Variante: Last, Wiederholungen bei Last, Zeit, Distanz.
- **Kraftpuls, aktualisiert am 22.12.2026.** Krafttraining funktioniert weiterhin ohne Gurt. In einem freien Krafttraining ist die Messung anfangs aus. Eine Vorlage darf sie vorgeben. Die manuelle Wahl gilt im laufenden Training für alle Übungen, auch für neue. Eine ausdrückliche Trainingspause unterbricht die Messung bis zur Fortsetzung. Beim nächsten Training gelten wieder die eigenen Vorgaben. Die subjektive Anstrengung bleibt freiwillig erfassbar.
- **[MVP]** **Import und Export von Kraftdaten** in einem eigenen, dokumentierten Format (JSON mit Schema, zusätzlich CSV zum Lesen): Einheiten mit Sätzen und Notizen, Vorlagen und eigene Übungen. Der Rundlauf Export → Import ergibt denselben Bestand. Für Verweise auf Übungen und für Validierungsfehler gelten dieselben Regeln wie beim Planaustausch (3.5), damit ein Assistent Kraftdaten lesen und Vorlagen schreiben kann.
- **[Nicht]** Geschätztes 1RM (ohne grenznahe Sätze und ohne RIR nur eine unscharfe Untergrenze), Kalorienschätzung, „Kraftstandards“-Tabellen, behauptete Volumenschwellen.

**Ein Training (Beschluss vom 23.12.2026)**

- Es gibt nur „ein Training“. Laufen, Kraft- und Stabilitätsübungen gehören in dieselbe Einheit, in beliebiger Reihenfolge und Anzahl. Vor dem Start ist keine Trainingsart zu wählen. Jede Bewegung behält ihre eigenen Messwerte und zählt einmal.
- **Übungszeiten entstehen von selbst.** Die Zeit seit der vorherigen Grenze gehört zu der Übung, deren Satz bestätigt wird. Grenzen sind der Trainingsbeginn, das Ende einer Bewegung, das Ende einer Pause und jeder bestätigte Satz. Pausen und die Zeit nach dem letzten Satz gehören zu keiner Übung. Einzelne Zeiten sind bei gesammelt eingetragenen Sätzen ungenau, ihre Summe stimmt. Ältere Trainings behalten ihre gespeicherten Zeiten.
- **Eine Dauer.** Zusammenfassung, Wochenzeile und Listen nennen die Übungszeit. Nur Trainings ohne Einzelzeiten nennen die Zeit vom Start bis zum Ende. Die laufende Uhr und die Aufschlüsselung auf der Trainingsseite zeigen zusätzlich die Gesamtdauer.
- Nach einer unterbrochenen Bewegung bietet die Trainingsliste „Fortsetzen“ und „Abschließen“ an.
- Beispiel zur Abnahme. 20 Minuten Laufen, dann drei Übungen im Zirkel: Bei eingeschalteter Zirkeloption genügt nach jedem Satz ein Tipp bei der jeweiligen Übung. Lauf, Übungszeiten, Pausen und der Rest ergeben zusammen die Dauer vom Start bis zum Ende.

### 3.3 Nachtragen, korrigieren, löschen

Ein versehentlich gestopptes Training oder ein vergessener Satz ist der Normalfall.

- **[MVP]** Vergangene Einheiten ohne Sensordaten manuell anlegen. Bei Ausdauer genügen Sportart oder eigene Aktivität und Datum für ein abgeschlossenes Training. Die Dauer ist freiwillig (Entscheidung 2026-12-30). Ohne sie zählt der Eintrag als Einheit und fehlt nur in Zeitsummen, eine Uhrzeit wird dann nicht gespeichert. Das gilt auch für den Verlaufsimport. Die angegebene Dauer zählt als Aktivzeit. Eine unbekannte Startzeit bleibt in Anzeige und Export leer. Ohne Uhrzeit gibt es keine Start- oder Stoppereignisse und keine zeitliche Überschneidungsprüfung. Ein expliziter Start um Mitternacht bleibt erhalten.
- **[MVP]** Sätze, Distanz, Belastungsempfinden und Zuordnung zum Plan nachträglich ändern. Satzbestätigung ist sofort rücknehmbar.
- **[MVP]** Bei einem vergessenen Ende die verstrichene Dauer einschließlich Pausen oder die Endzeit ändern. Die Vorschau zeigt altes und neues Ende. Aufgezeichnete Messwerte bleiben für die Wiederherstellung erhalten. Nur die wirksame Zeit zählt bei der Auswertung. [Regeln für Zeitkorrekturen](methods/training-time-edits.md)
- Ein versehentlich beendetes Training lässt sich aus der Zusammenfassung fortsetzen. Es bleibt dieselbe Einheit; die Zeit dazwischen gilt als Pause.
- **[MVP]** Einheiten teilen und zusammenführen; mögliche Duplikate werden angeboten, zusammengeführt wird nur auf Wunsch.
- **[MVP]** Löschen zeigt vorher, welche Soll-Ist-Verknüpfungen betroffen sind. Endgültiges Löschen umfasst Rohdaten und Zwischenspeicher und weist auf bestehende externe Sicherungen hin. Mit der Einheit werden in derselben Transaktion ihre Zuordnungen zu Terminen und Wochenvorgaben gelöscht, und aus einer gespeicherten Planwoche, in der sie zählte, wird nur ihre Zählung entfernt; kein anderes Training rückt dafür nach (3.4); die Bestätigung nennt die Zuordnung, die dabei entfällt; ein Training wird dabei immer über Art (Ausdauer, Kraft) und ID zusammen erkannt.
- **[MVP]** Zeit: lokales Trainingsdatum, Zeitzone (IANA), tatsächliche Dauer und UTC-Zeitpunkt werden getrennt gespeichert. Sommerzeit, Mitternacht und Reisen ändern die gewählte Wochenzuordnung nicht.
- **[MVP]** Einheiten: intern einheitlich, Anzeige und Import ausdrücklich (km/h oder min/km, kg oder lb).

### 3.4 Pläne, Phasen und Fähigkeiten

Die App ist Plan-*Editor* und Plan-*Begleiter*. Sie erzeugt keine Pläne.

- **Begriffe (Entscheidung 2026-12-13):** Der **Plan** (Trainingsplan) ist das übergeordnete Vorhaben über mehrere Wochen. Eine **Vorlage** ist der Inhalt *einer* Einheit, z. B. die Übungen einer Krafteinheit mit Satzzahlen; für das Vorbelegen der Sätze gelten die Regeln aus Abschnitt 3.2. Die Trainierenden bestimmen die tatsächliche Last und die Wiederholungen. Ein Plan sagt, *wann* (Termin) oder *wie oft* (Wochenvorgabe) trainiert wird.
- **Eine Planung (Entscheidung 2026-12-23):** Eine Vorlage sagt, was trainiert wird, und kann Tage tragen. Ein Training ist, was gemacht wurde. Die Woche zeigt beides, mit und ohne Plan. Plantermine und Vorlagentage sehen gleich aus. Ein Vorlagentag erscheint als erledigt, wenn an diesem Tag ein daraus gestartetes Training beendet wurde. Das ist nur Anzeige: Es zählt weder für Termine noch für Wochenvorgaben. Gespeicherte Vorlagen, Pläne und Austauschformate bleiben unverändert.
- **[MVP]** Ein **Plan** hat Phasen, Wochen, Termine und Wochenvorgaben und verweist über IDs auf Ziele und Fähigkeiten. Ein Plan kann mehreren Zielen dienen. Termine und Wochenvorgaben können nebeneinander stehen; ein Plan nur aus Wochenvorgaben ist gültig und ganz in der App anlegbar.
  - *Phase:* Name, Zielsetzung, Dauerspanne, Ein- und Austrittsbedingungen zum manuellen Abhaken. **[Ausbau]** Eine automatische Bedingung prüft alle Versuche einer ausgewählten Benchmark-Version gegen eine inklusive Unter- oder Obergrenze. Ein passender Versuch genügt. Die Anzeige nennt Wert und Datum. Der Phasenwechsel bleibt manuell.
  - *Woche:* lokales Startdatum in der Zeitzone des Plans, Typ (Belastung, Erholung, Tapering, Wettkampf), Sollwerte.
  - *Termin (geplante Einheit):* Schrittfolge oder Satzvorgaben, Fähigkeits-Tags, Priorität und entweder festes Datum oder Fenster, in dem er verschoben werden darf.
  - *Wochenvorgabe (Entscheidung 2026-12-13):* „N-mal pro Woche X“ ohne Datum und Uhrzeit: Titel, Art (Kraft, Ausdauer, Sonstiges wie Funktionstraining), Anzahl pro Woche (mindestens 1, höchstens 99 als Schutz vor Tippfehlern), bei Kraft optional eine Vorlage (ohne Vorlage: „beliebiges Krafttraining“), bei Ausdauer optional eine Sportart (ohne Sportart: jedes Ausdauertraining), Notiz und optional ein Gültigkeitszeitraum (von/bis; ohne Angabe ab der Woche des Anlegens, ohne Ende). Sie ist eine Regel auf Planebene und wird nicht in datierte Termine aufgefaltet. Keine Wochentage, keine Rotation, keine Lastvorgaben.
  - *Woche (Entscheidung 2026-12-13):* Es gibt genau eine Wochendefinition für Planwoche, Soll-Ist, Zuordnen und Auswertungs-Export: eine Woche des Plans (sieben Tage ab ihrem Startdatum; überlappen zwei, gilt die spätere), sonst Montag bis Sonntag. Eine Montagswoche, die an eine Planwoche stößt, endet bzw. beginnt dort und ist dann kürzer als sieben Tage; eine Wochenvorgabe verlangt auch in einer kurzen Woche die volle Anzahl. Jeder Tag und damit jedes Training gehört in einem Plan zu genau einer Woche.
- **[MVP]** **Start aus dem Plan:** Beim Start wird die gültige Vorgabe als unveränderliche **Soll-Fassung** an die Einheit geheftet. Sie enthält Termin-ID, Planrevision, lokales Datum mit Zeitzone, die Schritte oder Satzvorgaben samt Einheiten sowie die damaligen Ziel- und Fähigkeitsbezüge im Wortlaut, nicht nur als Verweis. Spätere Planänderungen, Umbenennungen und Archivierungen ändern sie nicht.
- **[MVP]** **Start aus einer Wochenvorgabe** (die Planwoche zeigt z. B. „Kraft A — 1 von 2 diese Woche“ mit Start, sofern die Vorgabe heute gilt): Kraft startet die verknüpfte Vorlage (ohne oder mit gelöschter Vorlage ein leeres Training), Ausdauer eine Aufzeichnung der Sportart, *Sonstiges* eine Aufzeichnung mit der Sportart „Freies Cardio“ (die allgemeine Aufzeichnung der App); alternativ wird ein nachgetragenes Training zugeordnet. Die Vorgabe wird beim Start bzw. Zuordnen wie ein Termin als Soll-Fassung angeheftet.
- **Weiter trainieren nach dem geplanten Lauf (Entscheidung 2026-12-23):** Eine Aufzeichnung aus einem Termin oder einer Wochenvorgabe beginnt ein gemeinsames Training, dem weitere Übungen folgen können. Die Soll-Fassung hängt am Training, nicht am Abschnitt. Es zählt genau einmal, sobald das ganze Training beendet ist; der Vergleich nimmt die Bewegungsabschnitte.
- **[MVP]** **Zählen für Wochenvorgaben:** Es zählen nur beendete Trainings; ein laufendes oder unterbrochenes, aus einer Vorgabe gestartetes Training erscheint dort als „läuft“ und zählt erst, wenn es beendet ist. Ein Training zählt für eine Vorgabe seiner Woche, wenn es aus ihr gestartet, ihr nachträglich zugeordnet wurde oder eindeutig passt: Krafttraining aus der Vorlage der Vorgabe (eine Kraftvorgabe ohne Vorlage nimmt jedes Krafttraining), Ausdauer in ihrer Sportart (eine Ausdauervorgabe ohne Sportart nimmt jedes Ausdauertraining), auch aus dem Trainingsbereich gestartet; *Sonstiges* zählt nie automatisch. **Automatisches Zählen entscheidet nie zwischen Plänen (Entscheidung 2026-12-13):** Ein Training zählt nur dann automatisch, wenn alle Vorgaben, zu denen es passt (Art, Vorlage oder Sportart, an seinem Datum gültig, egal ob schon voll), zu *einem* Plan gehören. Passen Vorgaben aus mehreren Plänen, zählt es automatisch für keinen; dann ordnet der Nutzer es zu. Die Seite des Trainings sagt das in einfachen Worten und listet die passenden Vorgaben. Ob mehrere Pläne passen, hängt nur von den Vorgaben der Pläne für dieses Datum ab, nicht davon, welche Woche schon gespeichert ist oder wann die App geöffnet wurde. Passt ein Training zu mehreren Vorgaben desselben Plans, gilt fest: zuerst eine, die in der Woche noch nicht voll ist; dann eine mit Vorlage bzw. Sportart vor einer allgemeinen; dann die Reihenfolge im Plan; die Trainings in der Reihenfolge ihres Beginns. Eine volle Vorgabe mit Vorlage blockiert also keine offene allgemeine, und sind alle voll, geht der Überschuss an die Vorgabe mit Vorlage bzw. Sportart. Automatisches Zählen ist sichtbar und durch Lösen („nicht zählen“) rücknehmbar; ein einmal zugeordnetes oder gelöstes Training zählt nie mehr automatisch. Ein Training zählt für höchstens einen Termin oder eine Vorgabe, und nur einmal. Mehr als verlangt ist neutral („3 von 2“), nichts wird blockiert oder als Versäumnis gefärbt. Ein Training zählt an seinem lokalen Datum. Eine Planänderung verschiebt nie eine Zählung: vor jeder Planänderung wird jede automatische Zählung der laufenden Woche als Zuordnung zu ihrer Vorgabe gespeichert. Wird eine Vorgabe mitten in der Woche entfernt, bleiben die schon gezählten Trainings dieser Woche gezählt und sichtbar (gleich, ob zugeordnet oder automatisch), der offene Rest wird ab dann nicht mehr verlangt: die Woche verlangt für sie genau so viel, wie gezählt hat. Eine neu angelegte Vorgabe bekommt immer eine neue Identität und nie den Schlüssel einer früheren, damit sie nie deren gezählte Trainings übernimmt.
- **[MVP]** **Nachträglich zuordnen:** Ungeplantes Training lässt sich einem Termin oder einer Wochenvorgabe zuordnen oder davon lösen. Die App zeigt die dafür gewählte Soll-Fassung zur Bestätigung; die Zuordnung ist rücknehmbar. Beim Teilen und Zusammenführen bleiben Zuordnungen je Abschnitt bzw. Satz erhalten.
- **[MVP]** **Wochenbilanz:** Absolvierte Termine werden gegen ihre angeheftete Soll-Fassung bewertet, offene gegen den aktuellen Plan. Wochenvorgaben zählen mit der Anzahl, die sie in jener Woche verlangten: maßgeblich ist die Planrevision, die am Ende der Woche (Mitternacht nach ihrem letzten Tag in der Zeitzone des Plans) galt. **Eine abgeschlossene Woche ist eine gespeicherte Fassung (Entscheidung B, präzisiert 2026-12-13):** Beim App-Start, bei der ersten Auswertung nach ihrem Ende, vor jeder Planänderung und vor jeder Änderung an Kraft-Vorlagen oder Übungsnamen speichert die App die Woche mit allem, was ihre Summen brauchen: ihren Tagen, den damals geltenden Vorgaben samt Wortlaut, Anzahl und Vorlagenname, den dafür gezählten Trainings (auch den automatisch gezählten, jeweils mit Art der Zählung), den in ihr fälligen Terminen (Schlüssel, Titel, Inhalt, ob und durch welches Training absolviert) und ihren pausierten Tagen. **Was eine abgeschlossene Woche festhält, und was nicht:** (1) Spätere Änderungen am Plan oder an Vorlagen ändern die Wochenvorgaben einer abgeschlossenen Woche nicht: weder ihren Wortlaut noch ihre Anzahl, ihren Vorlagennamen, welche Trainings für sie gezählt haben oder ihre Summen. Eine Vorlage, die am Dienstag umbenannt wird, erscheint in der am Sonntag beendeten Woche mit ihrem alten Namen. (2) Die eigenen Korrekturen des Nutzers an Trainings oder Tagen dieser Woche (spät beendetes oder importiertes Training, Nachtragen, Löschen, Zuordnen, Lösen, „nicht zählen“, Pausen-Marker) ändern die gespeicherte Woche, jede nur in ihrem eigenen Eintrag (siehe unten). (3) Wochentyp, Phase und die Zahlen-Wochenziele sind Angaben des aktuellen Plans; sie werden so gezeigt, wie der Plan sie heute hat, auch für vergangene Wochen. (4) Die Wochenbilanz bewahrt die Termine bei Abschluss. Bei erledigten Terminen zeigen Bilanz und CSV, ob das angeheftete Soll damals vom Plan abwich. Eine spätere Zuordnung verwendet den gespeicherten Termin auch nach Umbenennen oder Entfernen. Bestehende Trainings behalten ihre angeheftete Fassung, die bei älteren Zuordnungen abweichen kann. Siehe [Planherkunft und Wochenabschluss](methods/plan-history.md). (5) Passen Wochenvorgaben mehrerer Pläne zu einem Training, zählt es nirgends automatisch; der Nutzer ordnet es zu. Ein Termin ist höchstens einem Training zugeordnet: Hält ein anderes Training ihn schon (auch ein noch nicht beendetes), wird weder zugeordnet noch daraus gestartet, und die App sagt das. Eine Wochenvorgabe nimmt beliebig viele Trainings. Ein Termin, der später für einen Tag einer gespeicherten Woche angelegt oder geändert wird, ändert ihre Summen nicht; er bleibt als Planeintrag sichtbar. **Danach ändert sich eine gespeicherte Woche nur schrittweise und nur in dem, worum es bei einer Handlung des Nutzers geht:** Ein beendetes Training mit Datum in dieser Woche, das hinzukommt (spät beendete Aufzeichnung, Nachtragen, Import), wird einmal nach den Regeln oben gegen die gespeicherten Vorgaben und die gespeicherten Zählungen eingeordnet. Löschen eines Trainings entfernt nur seine Zählung. Zuordnen, Lösen und „nicht zählen“ ändern nur dieses eine Training; das gilt auch für einen gespeicherten Termin, der durch Zuordnen absolviert oder durch Lösen wieder offen wird. Ein Pausen-Marker ändert die gespeicherten pausierten Tage und die Summen, die daraus folgen (auch für die gespeicherten Termine). Kein anderes gezähltes Training rückt nach oder wandert, weder in dieser noch in einer anderen gespeicherten Woche, weder in diesem noch in einem anderen Plan. Eine Handlung, die an Trainings und Pausen nichts ändert (z. B. nur eine Tagesnotiz speichern), berührt keine gespeicherte Woche. Die Woche zeigt danach also nicht unbedingt, was sie gezeigt hätte, wäre die Handlung vor ihrem Ende geschehen; das ist gewollt, damit sich nichts unerwartet umsortiert. Keine Planänderung, Zeitzonenänderung, kein Entfernen oder Neuanlegen einer Vorgabe, kein anderer Plan, kein Rückgängig, keine Katalogänderung und kein Verstreichen der Zeit ändert die gespeicherte Fassung; was davon trotzdem sichtbar wird, steht in (3) und (4). Jeder Export und jede Sicherung speichert zuvor die beendeten Wochen; misslingt das vor einer Sicherung, wird keine Sicherung geschrieben. Eine Bedienung nimmt dafür genau einen Zeitpunkt, so dass eine Änderung um Mitternacht nie die gerade beendete Woche ersetzt. Lässt sich eine gespeicherte Woche nicht lesen, bleibt sie unverändert erhalten und wird dort, wo sie erschiene, als nicht lesbar angezeigt. Eine Handlung an einem Training, das es inzwischen nicht mehr gibt, ändert nichts, und die App sagt das. Der erste Tag eines Plans auf dieser Installation ist das lokale Datum seiner ersten Revision in deren eigener Zeitzone; er ändert sich nie, auch nicht mit der Zeitzone. Eine Woche, die davor endete, verlangt nichts, auch bei früherem „gültig ab“. **Wird ein Plan gelöscht** (Entscheidung 2026-12-13), werden seine gespeicherten Wochen und alle Zuordnungen zu ihm gelöscht, zu Vorgaben wie zu Terminen, nicht nur zurückgenommen: Was der Plan gezählt hat, geht verloren. Die Trainings selbst bleiben und sind wieder frei: Sie können nach den üblichen Regeln automatisch für einen anderen Plan zählen oder für denselben Plan nach einem erneuten Import (in Wochen, die noch nicht gespeichert sind). Die Löschbestätigung sagt genau das. Eine Änderung von „2-mal“ auf „3-mal“ heute ändert vergangene Wochen nicht. Übererfüllung erhöht die Summe nicht über das Verlangte hinaus. Ändert ein Import einen bereits absolvierten Termin, bleibt dieser absolviert und erscheint nicht erneut als offen; die Abweichung zwischen damaligem und heutigem Soll ist einsehbar.
- **[MVP]** **Vollständig in der App bearbeitbar:** Pläne, Phasen, Wochen, Termine und Wochenvorgaben anlegen, ändern, kopieren und löschen; Termine verschieben (Ziehen oder Datumsauswahl), tauschen, auslassen; Schritte und Satzvorgaben ändern. Der JSON-Austausch ist ein zweiter Weg, kein Ersatz. Jede Änderung ist rücknehmbar und steht mit Zeitpunkt und Urheber (lokal, Import) im Änderungsprotokoll.
- **[MVP]** **Soll-Ist** neutral formuliert („4 von 5 geplanten Einheiten“). Ein Termin gilt nur mit einem beendeten Training als absolviert; ein laufendes oder unterbrochenes zählt noch nicht. Dieselben Ist-Minuten zählen im Wochenumfang genau einmal.
- **[MVP]** **Fähigkeiten** sind frei definierbare Tags für Termine und Benchmarks (Vorschlag: aerobe Basis, Maximalkraft, Kraftausdauer, Zugkraft, Griff, Tragen, Sprungkraft, Beweglichkeit, Technik). Ein Tag sagt, was trainiert wurde, nicht, dass sich die Fähigkeit verändert hat; das zeigen nur Benchmarks.
- **[MVP]** **Benchmark:** frei definierter Test mit Aufbau, Seite, Hilfsmitteln, Abbruchbedingung, Messrichtung und Protokollfassung. Ergebnisse werden erfasst und als Liste gezeigt. **[Ausbau]** Verlaufsdiagramme; sie vergleichen nur Versuche derselben Fassung. Keine zusammengesetzten Fähigkeitswerte, keine allgemeinen Richtwerte.
- **[MVP]** **Pause-Marker** (krank, Reise, Pause): markierte Tage zählen im Soll-Ist als pausiert statt als ausgelassen. Eine Wochenvorgabe hat keinen Tag: Ihr offener Rest zählt nur als pausiert, wenn alle Tage der Woche, an denen sie gilt, pausiert sind; eine teilweise pausierte Woche verlangt die volle Anzahl. **[Ausbau]** Verschieben der verschiebbaren Termine und relativen Fristen nach einer Vorschau. Feste Ereignisdaten bleiben immer fest und sichtbar.
- **[MVP]** **Einschränkungen** mit Quelle, Gültigkeit und Geltungsbereich (z. B. „höchstens 3 Lauftage je Woche bis …“). Konflikte werden beim Planen erklärt, tatsächliche Überschreitungen protokolliert. Die App blockiert nichts.
- **[Ausbau]** Vorlagen für ganze Pläne (Kopie mit Herkunftsfassung), Hinweise zur Verträglichkeit von Kraft und Ausdauer.

### 3.5 Planaustausch

Pläne entstehen mit einem KI-Assistenten oder von Hand und werden wiederholt fortgeschrieben, während lokal bereits trainiert und verschoben wurde. Das Format ist JSON mit veröffentlichtem Schema und Beispielen.

**Identität**

- Jedes Dokument trägt Schemafassung, Plan-ID, Basisrevision und Modus. Eine Revision wird über eine ID mit Inhaltsprüfsumme bezeichnet, damit derselbe Stand auch nach einer Wiederherstellung oder auf einer zweiten Installation eindeutig erkannt wird. Ein Erstimport kennzeichnet eine leere Basis.
- Phasen, Wochen, Termine, Schritte, Satzvorgaben und Wochenvorgaben haben dauerhafte Schlüssel. Ein erster Import darf lesbare Schlüssel verwenden (`"run-b"`); die App ordnet sie im Namensraum des Plans einmalig internen IDs zu und exportiert sie unverändert.
- Ein neuer Schlüssel ist immer ein neues Objekt; die App rät keine Gleichheit.
- Verweise auf Übungen und Fähigkeiten enthalten Namensraum und ID. Ein maschinenlesbarer **Katalogauszug** (inklusive eigener Übungen, Messprofile, Einheiten, Fähigkeiten und Kraft-Vorlagen mit ihrer Austausch-ID) wird mit exportiert, damit der Assistent nur vorhandene Einträge referenziert. Eine Wochenvorgabe verweist über `strengthTemplateId` auf eine Vorlage; ein unbekannter Verweis ist ein Fehler mit der Liste der gültigen IDs. Wird eine verknüpfte Vorlage später gelöscht, bleibt die Vorgabe bestehen, zeigt „Vorlage fehlt“ und lässt sich weiter starten (leeres Training) und zuordnen. Wochenvorgaben sind eine Ergänzung innerhalb von Schemafassung 1; Dokumente ohne sie bleiben gültig. Snapshot und Patch tragen nur den aktuellen Plan, keine vergangenen Wochen; deren Verlauf reist nur mit einer vollständigen Sicherung. Ein Import auf einer anderen Installation erfindet deshalb für Wochen vor dem Import weder verlangte noch erfüllte Vorgaben. Ein Schlüssel, der durch Import oder Rückgängig wiederkommt, ist dieselbe Vorgabe; in der App neu angelegte Vorgaben bekommen nie einen früheren Schlüssel.

**Zwei Modi**

- **Snapshot** beschreibt genau einen Plan vollständig. Fehlende Objekte erscheinen in der Vorschau als *vorgeschlagene* Archivierung.
- **Patch** enthält einzelne Operationen. Abwesenheit bedeutet keine Änderung, Löschen ist ausdrücklich.

```json
{
  "schemaVersion": 1,
  "planId": "winter-a",
  "baseRevision": "r7-3f9c2ab41d07",
  "mode": "patch",
  "operations": [
    {"op": "set", "entity": "session", "id": "run-b",
     "field": "localDate", "value": "2027-01-13"}
  ]
}
```

**Import**

- Die Vorschau vergleicht je Feld drei Stände: Basisrevision, lokaler Stand, eingehender Stand. Sie ist zuerst nach Tagen mit geändertem Training geordnet.
- Regeln für das Zusammenführen:
  - Änderung nur auf einer Seite: wird vorgeschlagen.
  - Gleiche Änderung auf beiden Seiten: wird zusammengefasst.
  - Verschiedene Änderungen am selben Feld, oder Entfernen gegen Bearbeiten: der Nutzer wählt. Vorausgewählt ist nichts.
- Ist die Basisrevision unbekannt, bleiben alle betroffenen Änderungen unbestätigt. Die Vorschau bietet an, den aktuellen Plan neu zu exportieren, damit der Assistent auf dieser Grundlage arbeitet.
- Archivierung plus Neuanlage (typisch bei versehentlich umbenanntem Schlüssel) zeigt ausdrücklich die Folgen für offene und absolvierte Termine. Der Import lässt sich abbrechen und mit dem ursprünglichen Schlüssel wiederholen.
- Übernommene Dokumente werden an einer gespeicherten Identität wiedererkannt. Erneutes Einlesen erzeugt keine Revision, auch nicht nach zwischenzeitlichen lokalen Änderungen.
- Übernahme geschieht ganz oder gar nicht und erzeugt eine rücknehmbare Revision.
- Geprüft wird gegen das Schema *und* inhaltlich: unbekannte Verweise, doppelte IDs, falsche Einheiten, unmögliche Fenster (ein Termin muss innerhalb seines Fensters liegen; wer ihn in der App darüber hinaus verschiebt, ändert das Fenster im selben Schritt), Zyklen, zu tief verschachtelte Wiederholungen. Eine unbekannte Hauptversion wird abgelehnt. Freitext wird nie ausgeführt oder interpretiert.
- Fehler sind maschinenlesbar und exportierbar, damit der Assistent sie selbst beheben kann. Jeder Fehler nennt einen stabilen Code, die Stelle im tatsächlich eingereichten Dokument und was erwartet wird (Typ, Wertebereich oder zulässige Verweise):
  `{"path":"/operations/0/value","code":"unknown_reference","message":"…","value":"pullup","expected":"reference to an existing exercise","allowed":["local:pull-up"]}`
- Ein Konflikt ist kein Fehler, sondern eine gültige Änderung mit Entscheidungsbedarf.

**Drei Fälle als Abnahme für Etappe 0**

1. *Verschoben, absolviert, extern geändert:* Basis hat Dienstag mit vier Intervallen. Lokal auf Mittwoch verschoben und absolviert. Der eingehende Plan setzt fünf Intervalle. Ergebnis: aktueller Plan Mittwoch mit fünf, die Einheit bleibt gegen ihre Soll-Fassung (vier) als absolviert gewertet.
2. *Umbenannter Schlüssel:* Der eingehende Plan enthält `lauf-b` statt des absolvierten `run-b`. Ergebnis: Vorschau zeigt Archivierung von `run-b` und Neuanlage von `lauf-b` mit dem Hinweis, dass ein neuer offener Termin neben dem absolvierten entstünde.
3. *Änderung gegen alte Basis:* Lokal wurde auf Donnerstag verschoben, die eingehende Änderung setzt Freitag. Ergebnis: Feldkonflikt mit Wahl; eine unabhängige Laständerung im selben Dokument wird vorgeschlagen.

**Auswertungs-Export [MVP]:** kompakte Zusammenfassung eines Zeitraums für die Planfortschreibung. Vor dem Export werden Zeitraum und Felder gewählt und eine Vorschau gezeigt. Standardmäßig enthalten sind Soll-Ist (mit Wochenvorgaben und den dafür gezählten Trainings), Sätze, Einheiten-Kennzahlen und die Notizen zu Übungen und Einheiten; der Standort ist standardmäßig ausgeklammert.

### 3.6 Ziele

- **[MVP]** Ein Ziel deklariert Messgröße, Einheit, Richtung, Zielwert und Zeitfenster. Bei „n von m“ gehören Nenner, Mindestabdeckung und der Umgang mit fehlenden Tagen dazu. Ein fehlender Eintrag ist nie automatisch ein Ruhetag oder eine Null.
- **[MVP]** Zieltypen: Prozessziele (Einheiten je Woche), Leistungsziele (Kennzahl oder Benchmark), Ereignisziele (Wettkampf mit festem Datum und Eckdaten).
- **[MVP]** **Meilensteine** sind prüfbare Zwischenstände mit Datum.
- **[Ausbau]** **Ausweichziele** als Verweise ohne Zyklen; aktiviert werden sie nur ausdrücklich durch den Nutzer.
- **[MVP]** Langzeitansicht: Verlauf jeder Zielgröße über Monate und Jahre; abgeschlossene Ziele bleiben als Historie.
- **[Nicht]** Streaks, Punkte, Abzeichen, Schuld-Benachrichtigungen.

### 3.7 Belastung

Die App macht Belastung sichtbar. Sie sagt kein Verletzungsrisiko vorher und zeigt keine Ampel.

- **[MVP]** **Umfänge je Woche**, gezählt nach aktiven Segmenten: Laufminuten, Gehminuten, aerobe Minuten gesamt (inklusive Rad und anderem Cardio). Eine Laufminute zählt in beiden Summen. Zwischen den Größen gibt es keinen Umrechnungsfaktor.
- **[MVP]** **Vergleich mit dem längsten Lauf** (abschaltbar):
  - Nach einem Lauf wird dessen erfasste oder nachgetragene *Laufdistanz* mit dem längsten Lauf der vorangegangenen 30 Tage verglichen, mit Differenz und Bezugsdatum. Vor einem Lauf geschieht das nur, wenn der Plan ausdrücklich eine Distanz vorgibt; aus Zeitvorgaben wird keine Distanz errechnet.
  - Bei Geh-Lauf-Einheiten zählt nur die Distanz der Laufsegmente. Lässt sie sich nicht trennen, entfällt der Vergleich.
  - Liegt die Distanz *mehr als* 10 % über dem Bezug (genau 10 % nicht), steht dabei ein Satz zum Hintergrund: In einer Kohorte von 5.205 Läufern war das mit mehr Überlastungsverletzungen verbunden (Frandsen et al. 2025). Das ist ein Gruppenzusammenhang, keine individuelle Vorhersage, und er wurde für Distanz gezeigt, nicht für Laufminuten.
  - Bei leerem Bezugsfenster, fehlender Distanz oder nicht bestätigter Vollständigkeit der Historie entfällt der Prozentvergleich mit Begründung. Ein Tag ohne Eintrag gilt nicht als lauffrei.
- **[MVP]** **Eigene Grenzen:** Der Nutzer kann Grenzen für Umfänge selbst setzen (siehe Einschränkungen in 3.4). Nur diese erzeugen Hinweise beim Planen.
- **Beschwerden** werden nicht strukturiert abgefragt. Sie gehören in die Freitextnotiz an der Übung oder Einheit (3.2); Notizen sind in der Zeitleiste durchsuchbar.
- **[Ausbau]** Sprungkontakte, Bergab-Meter und Untergrund als erfassbare Größen.
- **[Nicht]** Wochenregel „höchstens 10 % mehr“ als Hinweis (ein kontrollierter Programmvergleich fand keinen Nutzen), Zwei-Wochen-Regel, Akut-Chronisch-Verhältnis (kein Nachweis, dass es individuell warnt), Diagnose, Heilungsaussagen, Freigabe zum Laufen.

### 3.8 Auswertung

- **[MVP]** Gemeinsame Zeitleiste aller Einheiten. Jede Zeile nennt Übungen und Bewegungen, Tag und Dauer.
- **[MVP]** **Übersicht** (Beschluss vom 23.12.2026). Der Reiter beantwortet drei Fragen ohne weiteren Tipp und bleibt beschreibend, ohne Ziel, Serie, Ampel oder Rat:
  - *Woche:* Anzahl der Trainings und Übungszeit wie auf Start, dazu Balken von Montag bis Sonntag. Ein Tipp auf einen Trainingstag öffnet das Training, bei mehreren am selben Tag erscheint eine Auswahl. Pfeile führen zu früheren Wochen bis zum ersten Training.
  - *Kraft:* die drei zuletzt ausgeführten Übungen der letzten 8 Wochen mit der höchsten Last je Training, erstem und letztem Wert. Aufwärmsätze und Versuche mit null Wiederholungen zählen nicht. Hat ein Training der Übung keine Last, zeigt die Linie Wiederholungen, Zeit oder Distanz. Bei nur einem Training steht der Wert ohne Diagramm.
  - *Bewegung:* Laufminuten je Woche über 8 Wochen, gezählt wie die Wochenumfänge (3.7) und einschließlich der Bewegungen in gemischten Trainings. Ohne Laufen erscheint die Bewegung mit der meisten Zeit.
  - Darunter die letzten drei Trainings und alle weiteren Ansichten als einfache Liste. Bereiche ohne Daten entfallen, ihre Ansicht bleibt über die Liste erreichbar.
- **[MVP]** Jede Ansicht beginnt mit *einer* Messreihe. Weitere Reihen werden gezielt zugeschaltet; Achsen sind beschriftet, Reihen teilen sich die Zeitachse, Lücken bleiben sichtbar.
- **[MVP]** Antippen eines Punkts zeigt Wert, Zeit, Runde oder Satz, Quelle und Qualität.
- **[MVP]** Jede Detailansicht öffnet die **Tabellenansicht** auch direkt, mit derselben Auswahl: Rohwerte und gefilterte Werte umschaltbar, Formel und Parameter dabei. Sie braucht keinen Diagrammpunkt und funktioniert damit auch bei Lücken, Einzelwerten und mit Bildschirmleser. Ein Einzelwert bekommt kein Diagramm.
- **[MVP]** Export der ausgewählten Tabellenzeilen als dokumentiertes CSV mit Einheiten, Zeitbasis, Filter und Lücken.
- **[MVP]** Beim Verdichten langer Reihen bleiben Extremwerte erhalten.
- **[MVP]** Ansichten: Einheit im Detail (HF, Tempo, Höhe, Runden, Schritte), Kraftverlauf je Übung (Sätze, Last und Wiederholungen über die Zeit, Bestleistungen), Wochenumfänge, Soll-Ist, Benchmark-Ergebnisse, Zielfortschritt, Kalender.
- **[MVP]** Bei neu berechneten Werten ist benannt, ob die damalige oder die heutige Einstellung (z. B. Bereiche) zugrunde liegt.
- **[Ausbau]** Vergleich zweier Zeiträume.

### 3.9 Tests, Zonen und Last (Ausbau)

Jede Methode wird einzeln freigegeben, sobald ihr **Methodenblatt** vorliegt: Eingaben mit Einheiten, zulässige Anker, Regel für die nötige Datenabdeckung, ausgeschlossene Abschnitte und ein durchgerechnetes Zahlenbeispiel mit Lücke. Begriffe wie „plausibel“, „ausreichend“ und „gleichmäßig“ werden dort in Zahlen festgelegt. Tests sind freiwillig, jederzeit abbrechbar und bei unpassendem Profil ausblendbar. Ein abgebrochener Test ändert nichts.

**Herzfrequenz-Bereiche**

- Gespeichert werden Sportart, Protokoll, Quelle, Datum und ob Grenzen ein- oder ausschließend sind. Labor- und eigene Werte sind direkt eintragbar.
- Zwei Schwellen ergeben **drei** Bereiche nach Seiler und Kjerland. Zusätzlich stehen für Laufen und Radfahren die sportartspezifischen Bereiche 1 bis 5c nach Friel zur Wahl. Sie verwenden den bestätigten Schwellenpuls der Sportart. Siehe [Methodenblatt](methods/hr-zones.md). Fünf Trainingszonen gibt es über ein benanntes Teilungsschema, das der Nutzer wählt, über vier selbst eingetragene Grenzen in Schlägen/min oder aus einer DFA-α1-Rampe. Vorausgewählt ist bei neuen Sätzen die Pulsreserve nach Karvonen mit Grenzen bei 60, 70, 80 und 90 %. Diese Grenzen sind eine verbreitete Trainingskonvention, die übrigen Schemata sind veröffentlicht. Ist nur eine Schwelle bekannt, wird das so gezeigt.
- Ohne Schwellen: Herzfrequenzreserve nur bei plausiblen Ruhe- und Maximalwerten, sonst ein datierter Prozentsatz einer geschätzten HFmax oder keine Bereiche. Die Tanaka-Formel ist eine Gruppenregression und wird als Schätzung gezeigt.
- Jede gültige Sekunde fällt in genau einen Bereich; Zeit ohne Herzfrequenz wird separat gezählt.
- Nur Ergebnisse, die Bereiche betreffen, bieten deren Änderung an; nie automatisch.

**Tests**

| Test | Ergebnis | Hinweise |
|---|---|---|
| HF-Spitze im Feldtest | höchste beobachtete Herzfrequenz je Sportart | wird als beobachtete Spitze bezeichnet, nicht als HFmax |
| 30-min-Zeitfahren | mittlere HF der letzten 20 min | protokollspezifischer Schätzer der Schwelle; Sportart und Renneinteilung zählen |
| Sprechtest | Stufe „bequem / unsicher / nicht bequem“ | fester Text, stufenweise |
| Rockport-Gehtest | Gehzeit über eine vermessene Meile, HF gemäß Originalprotokoll | VO2max-Schätzung nur, wenn die Gleichung zum Profil passt (untersucht: 343 Erwachsene, 30–69 Jahre); relative und absolute Werte getrennt |
| Cooper-Test, 2,4 km | Distanz bzw. Zeit | getrennte Reihen, da verschiedene Messgrößen |
| Kritische Geschwindigkeit | benanntes Modell mit Residuen | mindestens drei unterschiedlich lange Versuche |

- Für jede Methode werden Bezugsgruppe, Eingaben, Einheiten, Protokollabweichungen und die im Original berichtete Fehlergröße genannt. Die Messleistung selbst (Gehzeit, Distanz) wird immer ausgegeben; VO2max-Reihen sind nach Methode getrennt.
- **Tempo bei ähnlicher Herzfrequenz** unter vergleichbaren Bedingungen ersetzt die passive VO2max-Schätzung als direkt beobachtbare Verlaufsgröße.
- **[Nicht]** Passive VO2max-Schätzung aus Alltagsläufen, Conconi-Test.

**Last**

- *Subjektive Last:* Belastungsempfinden × Dauer in Minuten, in willkürlichen Einheiten, je Einheit einmal. Die Dauer schließt Satzpausen ein und ausdrücklich pausierte Abschnitte aus. Der Zeitpunkt der Erhebung wird gespeichert.
- *TRIMP* optional und getrennt davon, nur bei ausreichender HF-Abdeckung und plausiblen Ruhe- und Maximalwerten. Gleichung, Koeffizienten und Zeitgewichtung sind veröffentlicht. Die beiden Lastgrößen werden nie addiert.
- *Kurzes und langes Lastmittel* (exponentiell, 7 und 42 Tage als Einstellung) aus jeweils derselben Lastreihe, mit Formel, Startwert und Datenabdeckung. Tage ohne Eintrag bleiben von bestätigten Ruhetagen unterscheidbar. Ihre Differenz ist eine beschreibende Größe, keine Vorhersage von Leistung oder Ermüdung.
- *Geschwindigkeit je Herzfrequenz und Drift:* nur für gleichmäßige Abschnitte, als Geschwindigkeit geteilt durch HF, als `100 × (Quotient zweite Hälfte / Quotient erste Hälfte − 1)`; ein negativer Wert bedeutet weniger Geschwindigkeit je Herzschlag in der zweiten Hälfte. Ohne Bewertungsbänder.
- *Erholungspuls:* HF am definierten Belastungsende minus HF 60 s später, mit dokumentierter Haltung und aktiver oder passiver Erholung. Nach dem Belastungsende bietet die App dafür eine freiwillige 60-s-Nachmessung an. Ohne Messpaar kein Ergebnis.

### 3.10 Lernen

- **[MVP]** Ein Info-Blatt je Kennzahl: Herkunft (gemessen, berechnet, geschätzt), Formel, untersuchte Gruppe, Gütemaß mit Einheit, Grenzen. Erreichbar mit einem Tipp vom Wert.
- **[MVP]** Übungsanleitungen aus dem Katalog.
- **[Ausbau]** Ausführliches Glossar; Info-Blatt und Glossar teilen sich eine versionierte Quelle. Deutsch und Englisch.

### 3.11 Erholung (Zugabe, Morgenmessung vorgezogen)

Nachrangig, weil die Datenlage schwächer ist. Im MVP nur:

- **[MVP]** Körpergewicht mit Verlauf.
- **[MVP]** Tagesnotiz und Pause-Marker.

**Vorgezogen** (Beschluss vom 2026-12-11, parallel zu Etappe 1; Methodenblatt [morning-measurement.md](methods/morning-measurement.md)):

- **Morgenmessung** unter dokumentierter Haltung, Uhrzeit und Atmung. Das Protokoll (Haltung liegend/sitzend/stehend, Zeitpunkt, freie (nicht gesteuerte) oder geführte Atmung mit Rate, Einschwingzeit und Messfenster) ist versioniert; jede Änderung ergibt eine neue Fassung, wird im Verlauf markiert und startet die Basislinie neu. Voreinstellung: liegend, gleich nach dem Aufwachen, freie Atmung, 60 s Einschwingen und 120 s Messung. Die Messung ist geführt (Countdown, Herzfrequenz, Korrekturanteil, RR-Verlauf live; Signal am Ende), läuft bei gesperrtem Bildschirm weiter und hinterlässt bei Abbruch nichts.
- Gezeigt werden Roh-RR, korrigierte Intervalle, Zahl und Art der Korrekturen, zusammenhängende gültige Zeit, RMSSD, ln RMSSD und Ruhepuls (Mittel aus den korrigierten RR-Abständen des Messfensters). Der Ruhepuls gilt, wenn das Messfenster vollständig ist und mindestens eine durchgehende Minute enthält. RMSSD und ln RMSSD gelten zusätzlich nur bei höchstens 5 % Artefakten (korrigierte, verworfene und in zu kurzen Abschnitten liegende Abstände; Beschluss vom 2026-12-11), weil wenige korrigierte Schläge den mittleren Abstand kaum, RMSSD aber stark verändern. Ein ungültiger Wert zeigt „nicht gültig“ mit Grund statt einer Zahl.
- Zunächst als Einzelverlauf, mit Tabelle aller Messungen. Eine Basislinie wird erst freigegeben, wenn Wiederholbarkeit, Stabilisierung, Mindestzahl gültiger Tage, Mittelung von ln(RMSSD in ms), eine getrennte frühere Bezugsperiode und ein robustes Streumaß dokumentiert sind; nach einem Protokollwechsel beginnt sie neu. Das Methodenblatt legt diese Bedingungen fest (7-Tage-Mittel aus mindestens 4 Tagen gegen Median ± eine robuste Streuung der 60 Tage davor, mindestens 21 Werte; bis 2026-12-23 die halbe Streuung, die zu oft grundlos ausschlug), deshalb zeigt die Ansicht ln RMSSD die Basislinie, sobald genug Werte vorliegen. Abweichungen nach oben wie unten werden neutral gezeigt. Die 5-%-Artefaktgrenze, das 60-Tage-Fenster und die übrigen Schwellen der Basislinie sind Produktkonventionen und so benannt.
- **Ruhepuls einordnen** (Beschluss vom 2026-12-23, [Recherche 08](research/08-morning-measurement-insights.md)): Das Ergebnis sagt in einem Satz, ob der Ruhepuls im üblichen Bereich liegt, mit dem Bereich in Zahlen. Der Verlauf vergleicht das Mittel der letzten 4 Wochen mit den 4 Wochen davor und mit 4 Wochen ein Vierteljahr früher und sagt, ob der Unterschied klar ist. Ohne Farbe, Ursache oder Empfehlung. HRV bleibt als Kurve; weitere HRV-Funktionen sind nicht geplant.
- **HRV-Werte anzeigen oder ausblenden** (Beschluss vom 2026-12-13: einfacher Schalter Anzeigen / Nicht anzeigen; keine Blindphasen; ersetzt den zuvor gebauten Blindmodus): Jeder Bildschirm und jede Karte mit HRV- oder Morgenmessungswerten hat ein Augen-Symbol. Durchgestrichenes Auge: Die Werte sind ausgeblendet; ein Tipp zeigt sie (offenes Auge), der nächste blendet sie wieder aus. Alle Augen teilen eine Einstellung dieses Geräts (Voreinstellung: anzeigen), die einen Neustart überdauert; sie ist nicht Teil der Sicherung. Das Ausblenden betrifft nur die Anzeige: An Stelle eines Werts steht ein Strich; Daten, Exporte und Sicherungen enthalten immer alle Werte. Herzfrequenz im Training und die Erholungs-Herzfrequenz bleiben sichtbar. Sonst hängt nichts am Auge: keine Rückfrage, kein Warten, die Messung startet immer. Nach einer Messung zeigt dieselbe Ansicht in beiden Zuständen „brauchbar“ oder „nicht brauchbar“ mit Grund in Worten und „Neu messen“, darunter „Wie fühlst du dich?“: eine Skala mit fünf Punkten, je mit einem Tipp wählbar (1 „sehr schlecht“, 2 „schlecht“, 3 „mittel“, 4 „gut“, 5 „sehr gut“), und die Freitextnotiz; die Werte nur bei offenem Auge. Notiz und Skalenangabe sind gewöhnliche Felder: eine Notiz und eine Angabe je Messung, jederzeit änderbar, gespeichert wie die Notizen im Krafttraining. Die Angabe ist freiwillig; „keine Angabe“ ist etwas anderes als 3. Die App zeigt sie nur an: Sie bewertet sie nicht, färbt sie nicht als gut oder schlecht, setzt sie nicht mit Werten in Beziehung und leitet keine Empfehlung daraus ab; jeder Punkt hat seine Worte (nicht nur eine Farbe). „Mit Notizen vergleichen“ stellt jeden Messversuch mit Werten, Gültigkeit, der für die Basislinie gezählten Messung des Tages, Lage zur Basislinie (oder „noch nicht genug Daten“), Notiz und Skalenangabe nebeneinander, als Tabelle mit CSV-Export – ohne Bewertungsspalte.

Für Belastungstests gilt eine eigene Festlegung vom 24.12.2026. Das manuelle Schlafprotokoll entfällt.

- **DFA-α1** als experimentelle Ansicht. Versioniert werden Fenster, Trendbereinigung, Artefaktbehandlung, Interpolation, Rampenprotokoll und die Regel für den Schnittpunkt. Kein Schätzwert bei schlechter Qualität oder uneindeutigem Schnittpunkt, keine automatische Bereichsänderung.
- **Pulszonen aus DFA-α1** (Beschluss vom 26.12.2026): Unter dem Ergebnis einer Rampe steht „Als Pulszonen übernehmen“. Eine Vorschau stellt bisherige und neue Zonen gegenüber; erst die Bestätigung legt einen neuen Satz für diese Sportart ab heute an. Zone 2 endet an LT1, Zone 4 an LT2, die übrigen Grenzen sind gleichmäßig verteilt und von Hand änderbar. Fehlt eine Schwelle, gilt dafür der Wert der bisherigen Zonen ([Methodenblatt](methods/hr-zones.md)).
- **DFA-α1 live** (Beschluss vom 26.12.2026): Jede Ausdaueraufzeichnung zeigt α1, aktuellen Puls, mittleren Puls im selben Zweiminutenfenster wie α1 und den Verlauf seit Beginn. Live und im Test teilen sich α1 (links) und Fensterpuls (rechts) die Zeitachse mit horizontalem Zoom und Zeiträumen von 1, 5 und 10 Minuten. Die Linien bei 0,75 und 0,50 sind Richtwerte. Die Kurve ist darüber grün, dazwischen orange und ab 0,50 abwärts rot. Bei 3–5 % Korrekturen hat der Unsicherheitshinweis Vorrang vor der Bereichsangabe. Ohne verwertbare Daten steht der Grund statt einer Zahl. Es gilt derselbe Rechenweg wie bei der Auswertung danach ([Methodenblatt](methods/dfa.md)).
- **[Nicht]** Erholungs-Ampel, Schlafphasen, „Stress“-Werte, Vorhersage von Verletzung oder Krankheit, Diagnose von Rhythmusstörungen.

### 3.12 Körper und Ernährung [Ausbau]

Die folgenden Anforderungen beschreiben den Vollausbau. Für die gemeinsame Auswertung stehen [Health Connect und Dateiübernahme](konzept/health-connect.md) zur Verfügung.

- [Körper](konzept/koerper.md) umfasst Gewicht und Körperzusammensetzung, die Beurer BF720, eigene Messgrößen und Vorlagen mit einzelnen Versuchen je Messstelle, Seite und Verfahren. Caliper-Rohwerte bleiben einzeln erhalten. Für den Verlauf gilt voreingestellt der Median je Stelle und Sitzung. Für den gleitenden Wochenschnitt die vorhandenen Tagesmittel der letzten sieben lokalen Kalendertage einschließlich des gewählten Tages ab drei belegten Tagen gleich gewichten.
- [Ernährung](konzept/ernaehrung.md) umfasst ein lokales Tagebuch mit eigenen Mahlzeitengruppen, Produkten, Barcode, Vorlagen, Rezepten, Nährwerten und Zielen. Gebuchte Produktstände bleiben nachvollziehbar. Die optionale Online-Suche erfolgt in einer getrennt installierbaren App.
- [Gemeinsamer Tag und Auswertung](konzept/daten.md) verbinden die Bereiche über den lokalen Tag. Zeitachse und Auswahl sind gemeinsam, Einheiten und Datenabdeckung je Kennzahl erkennbar. Ein Körper- oder Ernährungseintrag erfüllt keine Trainingsvorgabe. Für die Weitergabe an Dritte beide Bereiche einzeln und ausdrücklich auswählen.

## 4. Import, Export, Backup

| Format | Export | Import | Verlust |
|---|---|---|---|
| Vollbackup (ZIP: Manifest, JSONL je Datentyp, Binärserien, Einstellungen) | MVP | MVP | keiner; einziges Format mit vollständigem Rundlauf |
| openScale 3.1.5 | Datenbank-ZIP, Schema 20 | ein Profil mit zugehörigen Bildern | Auswahl des Profils und der eigenen Versuche beachten |
| Waistline 3.11.1 | JSON mit Details oder Tages-CSV | Datenbank-JSON, Schema 34 | Tageswerte enthalten keine Einzelbuchungen. Zugangsdaten sind ausgeschlossen. |
| Plan (JSON, Snapshot und Patch) samt Katalogauszug | MVP | MVP | – |
| Auswertungs-Zusammenfassung (Text/JSON) | MVP | – | Zusammenfassung |
| Ausgewählte Tabellenzeilen (CSV) | MVP | – | Ausschnitt |
| Kraftdaten (eigenes JSON mit Schema; CSV zum Lesen) | MVP | MVP (JSON) | – |
| GPX 1.1 | MVP | – | HF nur als Erweiterung; manche Programme verwerfen sie |
| Rohdaten einer Einheit (RR, EKG, Beschleunigung als CSV) | MVP | – | – |

- **GPX:** Pausen und Lücken werden zu getrennten Streckenabschnitten, nie zu einer Verbindungslinie. Die über Empfangslücken geschätzte Distanz (Streckenfilter v2) steckt nur in der Zahl, nicht in der Geometrie; ein GPX-Programm, das die Linie nachmisst, kann deshalb eine kürzere Summe zeigen. Der Namensraum der Herzfrequenz-Erweiterung ist dokumentiert. Für die reine Kartenansicht gibt es eine Variante nur mit Standort.
- **CSV:** Schema, Dezimalpunkt, Zeichensatz, Einheiten und Darstellung fehlender Werte sind dokumentiert.
- **Katalogtexte:** Jeder weitergegebene Übungstext trägt die Quellen- und Lizenzangabe seiner Sprachfassung.
- Das [Vollbackup](formats/backup-format.md#health-data-from-database-version-14) erhält die Daten und Zuordnungen in Athlete. Für die [Rückgabe an openScale und Waistline](konzept/daten.md#rückgabe-an-die-quell-app) ist der übernommene Detailbestand maßgeblich. Ein erneuter Detailimport ersetzt nach Bestätigung auch lokale Bearbeitungen.
- Zusätzliche Formate und GPX-Import sind vorerst zurückgestellt. Der GPX-Export und die oben genannten CSV-Exporte bleiben im Umfang.

**Sicherung [MVP]**

1. Auf Wunsch täglich automatisch in einen gewählten Ordner (funktioniert mit Syncthing oder Nextcloud-Ordnersync), jederzeit auch von Hand. Ein konsistenter Stand wird vollständig geschrieben, erneut geöffnet und geprüft. Erst dann gilt er als letzte erfolgreiche Sicherung. Das Manifest enthält Format- und Codec-Fassungen, Größen und Prüfsummen.
2. Mindestens eine ältere Sicherung bleibt erhalten; ein abgebrochener Export verdrängt nie die letzte gute.
3. Angezeigt werden Zeitpunkt und Ziel der letzten *erfolgreichen* Sicherung. Erlischt der Zugriff auf den Zielordner oder ist die tägliche Sicherung überfällig, erscheint ein Hinweis dort, wo er auffällt (auf „Heute“), mit Sprung zur Datenseite.
4. Verschlüsselung optional: Schlüssel aus Passphrase mit dokumentiertem Verfahren und Salt, authentifizierte Verschlüsselung. Wiederherstellung funktioniert auf einer frischen Installation ohne das alte Gerät.
5. App-Daten sind vom automatischen Cloud-Backup der Plattform ausgeschlossen.

**Wiederherstellung [MVP]**

1. Die Sicherung wird in einem getrennten Bestand geprüft (Prüfsummen, Verweise, Größen); der Speicherbedarf wird vorab gezeigt. Umgeschaltet wird erst nach Erfolg.
2. Unterstützte ältere Fassungen werden im getrennten Bestand migriert. Unbekannte Fassungen werden vor dem Umschalten abgelehnt.
3. Bei falscher Passphrase, abgeschnittener Datei oder zu wenig Platz bleibt der bisherige Bestand unverändert.
4. Auf frischer Installation wird vollständig wiederhergestellt. Sind bereits Daten vorhanden, wird nach einer Vorschau **ersetzt**.
5. Während einer laufenden Aufzeichnung wird nicht umgeschaltet.
6. Archivinhalte sind begrenzt (Namen, Anzahl, entpackte Größe).

Das Zusammenführen zweier Sicherungsbestände ist zurückgestellt. Die Wiederherstellung ersetzt den Bestand nach Vorschau.

## 5. Sensoren und Plattform

### 5.1 Brustgurt

- Bei der Live-Aufzeichnung wird der H10 über das **Polar-SDK** angebunden, um alles zu bekommen, was er liefert: Herzfrequenz, RR-Intervalle, EKG (130 Hz) und Beschleunigung. Alles wird als Rohdaten gespeichert, in der Auflösung und mit den Zeitstempeln, die das SDK liefert.
- EKG und Beschleunigung werden bei der Live-Aufzeichnung von Ausdauereinheiten mit Gurt mitgeschrieben und liegen als eigene Dateien je Einheit vor. Der Speicherbedarf wird in den frühen Versuchen gemessen und in der App angezeigt; ältere Rohdateien lassen sich gezielt löschen, die Einheit bleibt dabei erhalten. Welche Beschleunigungsrate sinnvoll ist, entscheidet derselbe Versuch; bis dahin gilt 50 Hz bei ±8 g, EKG mit der höchsten angebotenen Einstellung. Format und Ablage: [raw-stream-format.md](formats/raw-stream-format.md).
- **[Ausbau] Etappe 4 · Interner H10-Speicher.** Unter „Ausdauer → Weitere Optionen → H10-Speicher“ wird ein Pulswert pro Sekunde aufgezeichnet. Die Sportart wird übernommen. GPS, Intervalle, RR, EKG und Beschleunigung entfallen. Athlete startet die Aufnahme auf dem Gurt. Das Handy kann danach außer Reichweite bleiben. Nach dem Wiederverbinden zeigt die App den Aufnahmestatus, kann die Aufnahme stoppen und die Einheit einmalig übernehmen. Der H10 hat Platz für eine Einheit. Eine vorhandene Aufnahme darf nicht stillschweigend überschrieben werden. Bei abgebrochener Übertragung bleibt sie auf dem Gurt. Athlete merkt sich beim Start die Kennung, Sportart und Zeitzone auf diesem Gerät. Nur zuordenbare Aufzeichnungen können übernommen werden. Die App bietet das Löschen erst nach erfolgreicher Übernahme an und prüft nach Bestätigung erneut Quelle, Länge und jeden Pulswert. Quelle und verfügbare Messreihen bleiben in der Einheit erkennbar. Siehe [Polar-SDK zum H10](https://github.com/polarofficial/polar-ble-sdk/blob/master/documentation/products/PolarH10.md).
- Das SDK steckt hinter einer eigenen Sensor-Schnittstelle, damit der Rest der App nicht davon abhängt und es einen simulierten Sensor für Tests gibt.
- Die Verbindung hat einzeln erklärbare Zustände (suchen, verbinden, koppeln, Datenströme aktiv). Nach jeder Wiederverbindung werden die Datenströme neu gestartet.
- Bei Verbindungsverlust während einer Live-Aufzeichnung zeigt die App „––“ statt des letzten Werts, meldet es einmal per Vibration und Ansage und zeichnet die Lücke auf.
- **Folgen der SDK-Entscheidung:**
  - Das SDK steht unter einer eigenen Polar-Lizenz und wird nur als fertige Bibliothek eingebunden. Der eigene Code bleibt MIT, die App als Ganzes ist damit nicht vollständig freie Software. Für GitHub-Releases und Obtainium spielt das keine Rolle; F-Droid würde sie so nicht aufnehmen.
  - Das SDK bekommt keinen Netzzugang: Die Internet-Berechtigung wird beim Bauen entfernt (SDK 9.0.0 meldet sie selbst nicht mehr an, die Entfernung bleibt als Schutz), und die Pipeline prüft, dass sie im fertigen Manifest fehlt. Ohne diese Berechtigung kann kein Code in der App ins Netz.
  - Kern der Lizenz („Polar SDK Limited License Agreement“): kostenlos, auch kommerziell; weitergegeben werden darf die Bibliothek in gebauter Form zusammen mit der App, zum Zweck der Datenübertragung zwischen Polar-Gerät und App; Copyright-Hinweis nötig; keine Verwendung des Namens Polar als Marke oder Werbung; beidseitig mit 90 Tagen Frist kündbar.
  - Es bringt eigene Abhängigkeiten mit (unter anderem RxJava), die in Etappe 0 mit dem restlichen Stack gebaut werden müssen.

### 5.2 Aufzeichnungsdienst und Zusagen

- Es gibt genau einen aktiven Rekorder mit gespeichertem Zustand (läuft, pausiert, unterbrochen, beendet).
- Empfangene Messwerte, Pausen, Runden und Schrittwechsel werden fortlaufend nummeriert in kurzen Transaktionen gesichert. Erst gesicherte Daten werden später zu Blöcken verdichtet.
- **Zusage:** Endet der Prozess unerwartet, gehen bei funktionierendem Speicher höchstens 5 Sekunden bereits *empfangener* Daten verloren. Gemessen wird je Messwert vom Empfang bis zum erfolgreichen Speichern, auch wenn kein weiterer Messwert folgt. Ein bestätigter Satz ist gespeichert. Die Zeit bis zum Wiederanlauf ist eine Lücke; nichts wird nachträglich erfunden.
- Schlägt das Schreiben fehl oder überschreitet es die Frist, wechselt die Anzeige zu „Aufzeichnung unterbrochen“ mit dem letzten gesicherten Zeitpunkt, begleitet von Vibration und Ansage, damit es auch bei gesperrtem Display bemerkt wird.
- Ein Neustart nur der Oberfläche übernimmt den laufenden Dienst. Nach einem Geräte-Neustart wird nur auf ausdrücklichen Wunsch fortgesetzt.
- Nach einem Prozessende bietet die App den letzten gesicherten Stand an, markiert die Einheit als unterbrochen und lässt fortsetzen oder abschließen. Stoppt der Nutzer oder das System den Dienst bewusst, nimmt die App nicht eigenmächtig wieder auf.
- Je Aufzeichnungsart werden nur die nötigen Diensttypen und Rechte verwendet: verbundenes Gerät für den Gurt, zusätzlich Standort für Outdoor. Grundtyp jeder Aufzeichnung ist „health“ (mit `HIGH_SAMPLING_RATE_SENSORS`, ohne Laufzeitabfrage), weil Android ab 14 für jeden Vordergrunddienst einen Typ verlangt und Indoor ohne Gurt sonst keinen passenden hätte. Die Begleitgerät-Rechte des SDK werden nicht gebraucht und bleiben entfernt. Indoor ohne Gurt ist ein eigener Betriebsfall (reiner Timer mit Ansagen), der weder Standort noch eine Geräteverbindung voraussetzt und auf dem Zielgerät getrennt abgenommen wird. Start nur aus der sichtbaren App. Der Wakelock gilt nur während der aktiven Aufnahme; eine Ausnahme von der Akku-Optimierung wird nur bei nachgewiesenem Bedarf erbeten.
- Bei verweigertem Standort, ausgeschaltetem Bluetooth, entzogenen Rechten oder gesperrtem Display bleibt der Zustand erklärbar. Die laufende Einheit ist als normale Benachrichtigung sichtbar; die hervorgehobene Variante (Live-Update) ist eine Zugabe, falls das System sie anbietet.

### 5.3 Standort und Zeit

- Standort kommt direkt vom Satellitenempfänger, weil die App nicht von Google-Diensten abhängen soll. Ein Fix je Sekunde ist angefordert, nicht garantiert.
- Je Fix werden Fixzeit, monotone Zeit, Genauigkeiten, Geschwindigkeit und Höhe mit Bezugssystem gespeichert. Luftdruckwerte sind eine eigene Reihe mit eigenem Messzeitpunkt und Einheit.
- Jeder Start und Neustart setzt einen Uhranker. Ein Sprung der Systemuhr oder verspätete Rückrufe erzeugen keine negativen Intervalle.
- Distanz, geglättetes Tempo und Anstieg haben getrennte, versionierte Filter; ältere Versionen bleiben ausführbar (Methodenblatt [distance-filter.md](methods/distance-filter.md)). Streckenfilter v1: Fixe mit Genauigkeit über 25 m verworfen; Lücke über 15 s trennt die Strecke; Distanz wächst erst, wenn die Position 5 m vom zuletzt gezählten Punkt entfernt ist (gegen Zittern im Stand); Sprünge über der Höchstgeschwindigkeit der Sportart (Laufen 12 m/s, Gehen 6 m/s, Rad und Sonstiges 30 m/s) verworfen, nach 5 Verwerfungen in Folge beginnt ein neues Teilstück. Lücken trennen die Strecke; Pausen werden weder überbrückt noch als Nulltempo gemittelt.
- Streckenfilter v2 (aktuell) wie v1, aber eine **Empfangslücke** über 15 s während laufender Aufzeichnung zählt mindestens die gerade Linie (Großkreis) zwischen dem letzten akzeptierten Fix davor und dem ersten danach: Wer erst in A und später in B war, hat mindestens diese Strecke zurückgelegt. Der Fix nach der Lücke muss vorher die Tempoprüfung bestehen (gerade Linie geteilt durch Lückendauer höchstens die Höchstgeschwindigkeit der Sportart); ein unplausibler Fix zählt als Verwerfung, und ein Neustart nach 5 Verwerfungen in Folge überbrückt nichts. Unter 5 m kommt nichts dazu; eine Obergrenze für die Lückendauer gibt es nicht, die gerade Linie bleibt eine Untergrenze. Pausen, Unterbrechungen und Fortsetzen nach Prozessende werden nie überbrückt. Ob ein Fix aktiv ist, entscheidet seine eigene Zeit zusammen mit der Sequenznummer gegenüber den aktiven Intervallen, nicht der Zustand bei der Zustellung; live und nachträglich gilt dieselbe Regel. Die Abschnitte bleiben getrennt; aktuelles Tempo, Tempo bei ähnlicher HF und Effizienz rechnen weiter nur innerhalb von Abschnitten. Die Zusammenfassung nennt den geschätzten Anteil und die Zahl der Lücken. Gespeicherte Zusammenfassungen abgeschlossener Einheiten werden beim App-Start im Hintergrund neu berechnet, eingegebene und korrigierte Distanzen bleiben in Kraft; jede Distanzkorrektur macht die Zusammenfassung in derselben Transaktion ungültig, sie wird sofort neu berechnet, und bis dahin zeigen Liste, Plan und Auswertungsexport keine Distanz statt einer veralteten.
- Indoor, Tunnel, schlechter Fix und fehlendes Barometer bleiben unterscheidbar. Liefert das Barometer nur Nullen, wird das gemeldet, ohne die Ursache zu behaupten.

### 5.4 Weiteres

- **OsmAnd:** Übergabe einer GPX-Datei mit zeitlich begrenztem Leserecht. Ist OsmAnd nicht installiert, wird die Datei gespeichert oder geteilt. Die weitergehende OsmAnd-Schnittstelle (Navigation, Live-Anzeige) ist zurückgestellt.
- **Sprachansagen** werden vorab offline geprüft; fehlt eine installierte Stimme, bleiben Vibration und Anzeige.
- **Berechtigungen:** Die Build-Pipeline vergleicht das fertige Manifest mit einer gepflegten Liste.

## 6. Bedienkonzept

Leitlinie: Der häufigste Schritt ist ein Tipp, die Tiefe liegt höchstens zwei Tipps hinter jeder Zahl.

**Navigation**

| Bereich | Inhalt |
|---|---|
| **Start** | Morgenmessung, darunter eine Trainingskarte: das laufende Training, sonst der heutige Termin aus Plan oder Vorlage, sonst das letzte Training zum Wiederholen. Die Karte nennt die Herkunft. Daneben „Neues Training“ und „Vorlagen“, darunter eine Wochenzeile mit Trainingstagen, Anzahl und Übungszeit ohne Ziel und Bewertung. Bei bereitem Gurt ist die erste Morgenmessung direkt startbar. Das heutige Ergebnis ist danach an derselben Stelle erreichbar. Unterbrochene Aufzeichnungen und Handlungsbedarf bei der Sicherung bleiben zugänglich. |
| **Plan** | Die Woche Tag für Tag mit beendeten Trainings und dem, was ansteht, darüber die Wochenvorgaben. Darunter „Vorlagen“ und „Ganzer Plan“ (Pläne, Import, Kalender, Wochenumfänge, Phasen, Ziele und Meilensteine, Ansichten) |
| **Auswertung** | Diese Woche, Kraft und Bewegung als kleine Diagramme, die letzten Trainings, darunter alle weiteren Auswertungen als Liste (siehe 3.8) |
| *Profil* | Geräte, Einstellungen und Verwaltung. Unter „Einstellungen“ öffnet „Morgenmessung“ direkt das Protokoll. Oben lässt sich die Messung mit dem gespeicherten Protokoll starten. |

Laufende Aufzeichnungen, Krafttrainings und Morgenmessungen bleiben in allen drei Reitern erreichbar, auf Start über die Trainingskarte. Das Morgenmessergebnis endet mit „Fertig“ auf Start oder führt mit „Zum Verlauf“ dorthin zurück, wenn es aus dem Verlauf geöffnet wurde.

**Training live**

Verbindliche Bedienanforderungen vom 20.12.2026, überarbeitet am 24.12.2026

- **Eine Liste.** Alle Übungen und Bewegungen stehen in einer Liste in ihrer Reihenfolge. Jede Übung ist eine Karte, die unabhängig auf- und zuklappt. Beliebig viele dürfen offen sein.
- **Zugeklappt** zeigt die Karte nach dem ersten zählenden Satz den letzten gespeicherten Satz. Der kleine Haken öffnet die Eingabe. Vor dem ersten Satz oder mit der Zirkeloption zeigt sie den nächsten Satz und eine Taste zum Bestätigen der angezeigten Werte. Fehlen Werte oder sind sie ungültig, öffnet die Taste die Karte.
- **Zeitangaben** bleiben intern sekundengenau. Vorbelegte ganze Minuten ab fünf Minuten erscheinen als Minuten. Bei der Zeitübung „Sauna“ beginnt der erste Satz mit 15 Minuten oder der Vorgabe des Trainerplans, weitere übernehmen den letzten zählenden Satz. Die Tasten ändern Minuten um eins und Sekunden um fünf.
- **Aufgeklappt** folgen der Hinweis aus der Vorlage, das letzte Mal, die heutigen Sätze, Gewicht und Wiederholungen nebeneinander, die Bestätigung, die Pausenzeit und „Rückgängig“. Reicht die Breite oder die Schriftgröße nicht, stehen die Felder untereinander. Ändern bietet Übungen mit denselben Messwerten an. Satzart, Notiz, Verlauf, Ändern und Entfernen liegen im Menü der Karte; Pause, Puls, Trainingsnotiz und Löschen im Menü der Seite.
- **Sätze korrigieren.** Bestätigte Sätze stehen in ihrer Reihenfolge ohne vorangestellte Nummer. „Rückgängig“ neben der Pausenzeit gilt für den letzten bestätigten Satz der jeweiligen Übung, auch nach dem Wechsel zu einer anderen Karte. Ein Tipp auf die Werte eines beliebigen Satzes öffnet den Dialog zum Ändern oder Löschen. Entfernte Sätze lassen sich am ursprünglichen Platz wiederherstellen. Das funktioniert auch nach Trainingsende.
- **Reihenfolge ändern** am Griff der Karte, ebenso über „Nach oben“ und „Nach unten“. Auch fertige Bewegungen lassen sich im laufenden und beendeten Training verschieben. Zusammenfassung und Wiederholung übernehmen die Reihenfolge. Vorgaben, Werte und Zeiten bleiben erhalten.
- **Eine Auswahl.** Bewegungen und Übungen werden gemeinsam gesucht. Zuletzt benutzte stehen oben, danach alle nach Namen. „Neues Training“ öffnet diese Auswahl; die erste gewählte Übung startet das Training.
- **Satzeingabe.** Die Taste „Satz … bestätigen“ gehört in die jeweilige Übung unmittelbar unter die Eingabefelder und Satzmarkierungen, vor Notizen und weiteren Aktionen. Bei einer übernommenen Folge steht sie unmittelbar unter der ersten offenen Zeile. Gewicht und Wiederholungen sind vor dem Bestätigen gemeinsam ablesbar. Die Beschriftung nennt die Einheit, etwa „kg“, „kg extra“ oder „kg je Seite“. Negative Werte bleiben bei Körpergewichtsübungen möglich.
- **Puls im Blick.** Bei laufender Pulsmessung steht oben ein kleiner aktueller Wert, auch beim Scrollen und bei offener Tastatur. Bei fehlendem Signal muss die Anzeige den fehlenden Empfang von einer ausgeschalteten Messung unterscheiden. Keinen alten Wert weiter anzeigen.
- Die Reihenfolge ist frei, auch mehrere Sätze derselben Übung hintereinander sind möglich. Eine Bestätigung lässt die andere Eingabe, deren offene Sätze und deren Satznummer unberührt. Keine Übung wird automatisch abgeschlossen. Übungen ohne Satz lassen sich über das Menü der Karte entfernen. Sonst bleiben sie für die nächste Wiederholung erhalten; Zusammenfassung und Protokoll zeigen sie nicht.
- **Gleiche Trefferfläche.** Nach erfolgreichem Speichern gleicht die Liste die tatsächliche Verschiebung durch automatisches Scrollen aus. Bei unveränderter Tastatur und Fenstergröße erscheint die Taste für den Folgesatz am zuvor angetippten Ort. Das gilt beim ersten Satz mit neuer Uhr, bei wachsendem Protokoll und beim Übergang vom letzten übernommenen zum frei erfassten Satz. Danach ist die Liste wieder frei scrollbar.
- **Rückmeldung.** Erst nach erfolgreichem Speichern steigt ein Häkchen in der Farbe der Taste (grün, im pinken Design bordeaux) von ihr auf und verblasst. Bei ausgeschalteten Systemanimationen steht es kurz still über der Taste. Die Taste behält dabei ihre Farbe, bleibt bedienbar und zeigt gleich die nächste Satznummer; ein weiterer Tipp bestätigt den nächsten Satz. Nur bis der gespeicherte Satz in der Liste steht (Sekundenbruchteile), erzeugt ein Tipp keinen weiteren. Bei einem Fehler bleiben Eingabe und Satznummer erhalten. Keine Erfolgsmeldung bei Fehlern.
- **Abschluss.** „Training beenden“ steht am Ende der scrollbaren Liste und fragt nicht nach. Es folgt eine Zusammenfassung mit Übungen und Bewegungen, dem Vergleich mit dem letzten Mal, der Anstrengung von 0 bis 10 in einer Zeile (freiwillig, sofort gespeichert) und einer Notiz. „Fertig“ führt zu Start, „Doch weiter trainieren“ zurück in dasselbe Training.
- **Sätze übernehmen.** Ein Eintrag im Menü der Übung verwendet das jüngste abgeschlossene Training mit mindestens einem gültigen Satz derselben Übungsvariante am selben Gerät. Auch bei Wiederholung eines älteren Trainings zählt die jüngste passende Einheit. Reine Notizen, spätere Einheiten und zurückgenommene Sätze überspringen. Korrekturen berücksichtigen.
- **Offene Sätze.** Ein Tipp zeigt sofort alle noch ausstehenden Sätze in ursprünglicher Reihenfolge mit Einzelgewichten und Wiederholungen bzw. den üblichen Messwerten. Bereits bestätigte Positionen bleiben erhalten. Jede offene Zeile ist vorab einzeln änderbar. Änderungen bleiben beim Übungswechsel erhalten. Aufwärm- und Dropsatzkennzeichen übernehmen, Versagen und RIR neu erfassen. Erst einzeln bestätigte Sätze zählen zum Training. Verwerfen entfernt nur Entwürfe.
- **Persönliche Rekorde.** Der erste gültige Gewichtseintrag jeder Übungsvariante setzt die Vergleichsbasis. Ein neues Höchstgewicht hat Vorrang. Zusätzlich zählt bei Gewicht und Wiederholungen die Zahl der Arbeitssätze mit mindestens der gerade bestätigten Last und mindestens der gerade bestätigten Wiederholungszahl. Sobald die laufende Einheit die beste einzelne frühere Einheit darin übertrifft, erscheint bei jedem weiteren Rekord erneut Konfetti. Gleichstand, Aufwärmsätze, Drop-Teile, zurückgenommene Sätze und Versuche mit null Wiederholungen zählen nicht. Die Meldung nennt Übung, Gewicht, gegebenenfalls je Seite, und bei einem Satzrekord die Zahl der Sätze und Wiederholungen. Sie erscheint einmal pro erfolgreicher Live-Bestätigung und erfordert keinen Tipp. Übernahme, Korrektur, nachträgliche Eingabe und erneutes Öffnen lösen keine Feier aus.

Abnahme am Gerät

1. Mit geöffneter und geschlossener Tastatur je drei Sätze am gleichen Punkt bestätigen. Pro Tipp wird genau ein Satz gespeichert. Nach jedem Speichern steigt ein Häkchen auf; die Taste behält ihre Farbe und zeigt die nächste Nummer.
2. Frühere Folge 40, 45 und 50 kg. Heute 37,5 kg bestätigen. Der nächste Satz zeigt 37,5 kg. Bei ausdrücklicher Übernahme bleiben die bestätigten 37,5 kg erhalten, die offenen Sätze zeigen 45 und 50 kg. Den letzten vorab ändern und nach Übungswechsel prüfen.
3. Nach fünf Einheiten mit je drei Sätzen à 90 kg × 3 lösen heute erst der vierte und jeder weitere solche Satz Konfetti aus. Bei erstmals 95 kg löst jeder Satz genau eine Meldung aus. Erneutes Öffnen bleibt ohne Konfetti.
4. Beim Anlegen und Bearbeiten einer eigenen Übung mit geöffneter Tastatur eine mehrzeilige Anleitung eingeben. Beim Zeilenumbruch, beim Wechsel der Wortvorschläge und bei einer langen Anleitung müssen Cursor, aktive Textzeile, „Abbrechen“ und „Speichern“ sichtbar bleiben. Die Ansicht darf nicht zwischen zwei Positionen springen. Direkt bei geöffneter Tastatur speichern und den vollständigen Text beim erneuten Öffnen prüfen.
5. Die Zirkeloption einschalten, drei Übungen zuklappen und im Zirkel je zwei Sätze mit einem Tipp bestätigen. Jede Übung zählt ihre Sätze unabhängig, alle Werte bleiben erhalten.
6. Drei bereits ausgeführte Sätze unmittelbar nacheinander eintragen. Im Protokoll stehen drei Sätze. Die kurzen Eingabeabstände erscheinen weder als Satzpausen noch als Hinweis auf zu kurze Erholung.
7. Die dritte Übung am Griff an die erste Stelle ziehen, dann mit „Nach unten“ wieder zurück. Vorbelegte Werte und Vorgaben wandern mit. Nach dem Beenden „Doch weiter trainieren“ wählen und einen weiteren Satz bestätigen.
8. Bei früher sechs Wiederholungen heute drei bestätigen. Für den nächsten Satz stehen drei in der Eingabe. Sechs bleiben als Vergleich sichtbar. Bei der zweiten Übung acht bestätigen und zur ersten zurückkehren. Die erste zeigt weiterhin drei.
9. Puls im freien Training einschalten, Sätze zweier Übungen bestätigen, Training pausieren und fortsetzen. Oben beim Scrollen auf aktuellen Puls bzw. Signalausfall achten. Puls ausdrücklich ausschalten und erneut wechseln. Das nächste freie Training beginnt ohne Messung.
10. Drei gleiche Sätze bestätigen, dann einen Satz einer anderen Übung. Beide Karten erneut öffnen. In der ersten den mittleren Satz durch Antippen löschen und wiederherstellen. „Rückgängig“ muss danach den dritten Satz in die Eingabe übernehmen. Die zweite Karte behält ihren Satz.

**Eigene Übungen anlegen und bearbeiten**

- Die Tastatur darf weder die aktive Eingabe noch die Bedienelemente zum Speichern und Abbrechen verdecken. Beide Aktionen sind während der Eingabe ohne Scrollen erreichbar. Beim Tippen bleibt der Rahmen der Ansicht stabil. Nur der Formularinhalt oder der Text im mehrzeiligen Feld scrollt so weit, wie für die Sichtbarkeit der Eingabestelle erforderlich. Das gilt auch beim Aufruf aus der Übungssuche und bei großen Schriftgrößen.

Weitere Bedienregeln

- Die Werte vom letzten Mal stehen mit ihrem Tag über den heutigen Sätzen. Ein Tipp bestätigt den Satz mit den vorbelegten Werten, die Bestätigung ist rücknehmbar, der letzte Satz bleibt editierbar.
- Antippen eines Werts öffnet die Eingabe mit Schrittknöpfen und Ziffernfeld. Dezimalkomma, externe Tastatur und Bildschirmleser funktionieren gleichwertig.
- Antippen der Übung zeigt alle früheren Sätze dieser Variante, die früheren Notizen und die Bestleistungen.
- Beim Zuklappen und beim Wechsel zu einer anderen Übung bleiben die Eingaben erhalten.
- Tage heißen „Heute“, „Gestern“ oder „Montag“, ältere erscheinen als Datum wie „21.12.“.

**Ausdauer live**

- Die Einstellung einer Bewegung (drinnen oder draußen, frei oder Intervalle, Puls) ist wie beim letzten Mal vorbelegt. Ein fehlender Gurt ist ein kleiner Hinweis, keine Warnung.
- Bei Intervallen stehen der aktuelle Schritt mit Restzeit und der nächste Schritt zuerst und am größten. „Bildschirm anlassen“ und Puls liegen im Menü. Nach dem Beenden einer Bewegung erscheint wieder die Trainingsliste.
- **Ablesbarkeit während der Bewegung (20.12.2026).** Bewegungszeit und aktueller Puls sind die beiden größten Werte. Die Zeit hat eine eigene volle Zeile und bleibt auch ab einer Stunde vollständig lesbar. Den verfügbaren Platz auch ohne GPS für aussagekräftige Messwerte nutzen. Keine große ungenutzte Fläche bei gleichzeitig klein dargestellter Bewegungszeit.
- Durchschnitts- und Höchstpuls der aktiven Zeit direkt zeigen, sobald gültige Werte vorliegen. Bei GPS-Aufzeichnung Distanz, aktuelles Tempo und Durchschnittstempo ohne Aufklappen anzeigen. Sobald eine Pause die Zeiten unterscheidet, zusätzlich die verstrichene Gesamtzeit zeigen. Ohne GPS keine erfundene Strecke oder Geschwindigkeit.

- Die erste Seite zeigt aktuellen und nächsten Schritt, Restzeit, Herzfrequenz und Signalstatus. Weitere Seiten (Runden oder alle Schritte, Verlauf, DFA α1) sind per Wischen *und* per Schaltfläche erreichbar.
- Die Bildschirmsperre hat eine sichtbare Entriegelung. Pause und Fortsetzen sind einhändig erreichbar; Beenden wird getrennt bestätigt, außer innerhalb eines Trainings: Dort läuft die Einheit weiter.
- Keine Aufgabe erfordert zwingend eine Wischgeste, einen Langdruck oder das Erkennen einer Farbe.

**Plan**

- Der Reiter zeigt eine Woche: mit Plan dessen Woche, sonst Montag bis Sonntag. Pfeile führen zu anderen Wochen. Jeder Tag nennt beendete Trainings nach ihrem Inhalt und danach, was ansteht. Der heutige offene Eintrag hat „Starten“, jeder Eintrag öffnet sich beim Antippen, ein leerer Tag ab heute hat ein „+“ für eine Vorlage. An einem pausierten Tag wird nichts zum Start angeboten.
- Darüber stehen die Wochenvorgaben der gezeigten Woche mit Fortschritt als Text („1 von 2“) und Start, sofern der Plan welche hat. Anlegen, Bearbeiten, Kopieren und Entfernen (rücknehmbar, im Änderungsprotokoll) liegen auf der Seite des Plans bzw. der Vorgabe. Kein Datum und keine Uhrzeit sind nötig.
- Termine verschieben per Datumsauswahl, rücknehmbar.
- **Vorlagen** stehen in einer Liste ohne Unterscheidung ihrer Herkunft. Tage werden im Monatskalender angetippt, der Ablauf einer Bewegung im Schritteditor festgelegt. Wochenziele werden aus einer Liste gewählt; unbekannte Namen bleiben erhalten und sichtbar. Zeitzonen fragt die App nicht ab.
- Importvorschau wie in [3.5](#35-planaustausch).

**Gestaltung**

- Dunkel als Standard, dazu Hell und Pink. Das [gemeinsame Bedienkonzept](konzept/ui.md) gilt für den Intervall-Editor, die Trainingsansichten und die Bereiche Körper und Ernährung. Die drei Hauptreiter bleiben.
- **Zusammengehörige Bedienelemente** stehen auf einer abgesetzten Kartenfläche mit rundum sichtbarem Rand. Gerade im dunklen Design müssen Anfang und Ende jeder Übung erkennbar sein. Der Rand hat mindestens 3:1 Kontrast zur Seite und zur Kartenfüllung.
- Farbe trägt nie allein eine Bedeutung.
- Flächen, Abstände und dezente Trenner gliedern die Seite. Wichtige Aktionen und ihr Zustand sind mit sichtbarer Beschriftung und Symbolen erkennbar. Text erreicht mindestens 7:1, Nebentext mindestens 4,5:1; Umrisse von Bedienelementen, Diagrammlinien, Markierungen und die Ränder schattierter Diagrammbereiche mindestens 3:1 auf jeder Fläche, auf der sie stehen. Ausgewählte Chips und der aktive Reiter sind hell gefüllt (mindestens 3:1 zur Umgebung), Chips tragen zusätzlich ein Häkchen. Ein Unit-Test prüft diese Werte für die gesamte Farbpalette.
- Deutsch und Englisch von Anfang an, metrische Einheiten als Voreinstellung.
- Große Schrift, Querformat und Bildschirmleser gehören zur Abnahme.
- Berechtigungen werden erst abgefragt, wenn sie gebraucht werden.

Farben, Schriften und Detailgestaltung werden nach den Nutzungskonzepten festgelegt.

## 7. Datenmodell (Überblick)

- **Katalog:** Übung (Messprofil, Lastkonvention, Kategorie, Muskeln), Variante, Stufenfolge einer Fertigkeit, Fähigkeit, Sportart, eigene Aktivität (Name, zählt als Training). Je Text und Sprache: Quelle, Autor, Lizenzfassung, Link, Bearbeitungsvermerk.
- **Protokoll:** Einheit (Typ, lokales Datum, Zeitzone, UTC-Zeit, Dauer, Belastungsempfinden, Termin- oder Wochenvorgaben-ID und angeheftete Soll-Fassung) → Kraftübung → Satz; Runden und Schritte; Benchmark-Ergebnis; Körpermaß; Notiz an Übung, Einheit und Tag. Korrekturen als eigene Schicht mit Verlauf.
- **Zeitreihen:** zuerst fortlaufend gesicherte Einzelwerte, danach verlustfrei verdichtete Blöcke. Je Kanal sind Codec, Byte-Reihenfolge, Einheit, Skalierung, Darstellung fehlender Werte und Zeitbasis veröffentlicht. Pausen und Lücken bleiben im Inhalt erhalten. Der Speicherbedarf wird gemessen (inklusive Indizes und Sicherung), nicht geschätzt.
- **Planung:** Plan (Revisionen, Änderungsprotokoll) → Phase → Woche → Termin; Plan → Wochenvorgabe (Anzahl pro Woche, Verweis auf eine Vorlage oder Sportart, Gültigkeit; Entscheidung 2026-12-13); Zuordnung Training → Termin oder Wochenvorgabe mit angehefteter Soll-Fassung; Ziel, Meilenstein, Ausweichziel; Einschränkung; Benchmark-Definition; Vorlage (Inhalt einer Einheit).
- **Körper und Ernährung im Ausbau** umfassen Messereignisse, Messvorlagen und Versuche, versionierte Lebensmittel und Rezepte, Tagebuchpositionen, Zielstände, Anhänge sowie Herkunft und Beziehungen gemäß [Datenkonzept](konzept/daten.md).
- **Profil:** Bereiche und Schwellen (datiert, je Sportart, mit Quelle), Sensoren, Einstellungen.
- **Abgeleitet:** neu berechenbarer Zwischenspeicher. Jeder Wert kennt Eingangsrevisionen, Parameter, Algorithmus-Version und Gültigkeitszeitraum.
- **IDs:** UUIDv7 als Identität; Sortierung und Revision haben eigene Felder. Der Zeitanteil einer exportierten UUID kann den Erstellzeitpunkt verraten.

## 8. Technik

| Thema | Entscheidung | Alternative |
|---|---|---|
| Plattform | natives Kotlin mit Jetpack Compose | – |
| Android-Versionen | Ziel-SDK aktuell, Mindest-SDK 34 | – |
| Datenbank | Room (SQLite) | SQLDelight |
| Bluetooth | Polar-SDK für den H10, gekapselt hinter einer Sensor-Schnittstelle | – |
| Diagramme | Vico für Übersichten, eigene Canvas-Diagramme für dichte Zeitreihen | KoalaPlot |
| Karte | Streckenlinie in der App, Kartendarstellung in OsmAnd | – |
| Abhängigkeitsinjektion | Hilt | Metro |
| Lizenz | MIT für eigenen Code; Polar-SDK unter dessen eigener Lizenz | – |
| Eine App oder mehrere | eine App mit einer Datenbank | – |

- **Versionen:** Etappe 0 friert einen Versionskatalog erst ein, nachdem ein verkleinerter, signierter Release-Build und ein Migrationstest gelaufen sind. Veröffentlichte Versionsnummern allein sind kein getesteter Build.
- **Fremdmaterial:** Beim Übungskatalog nur freigegebene wger-Datensätze einpacken, mit Quelle, Autor und Lizenzfassung je Text. Bei Lebensmittelkatalogen Datenlizenz, Quellen, Bearbeitung und Weitergabe je Paket prüfen. Alle bearbeiteten Daten bleiben unter ihrer Lizenz zugänglich. Bei Übernahmen aus Apache-lizenziertem Code werden Datei und Revision geprüft, Lizenz- und NOTICE-Hinweise erhalten und Änderungen gekennzeichnet. Aus GPL-/AGPL-Projekten werden nur Ideen übernommen. Das gilt auch für Testdaten.
- **Warum eine App:** Soll-Ist und Wochenumfänge brauchen Kraft- und Ausdauerdaten gemeinsam. Die Unix-Idee wird an den Rändern (Dateiformate, Intents) und innen über eigenständige Module umgesetzt.
- **Modulschnitt:** reine Kotlin-Module ohne Android für Datenmodell, Berechnungen, Dateiformate, Planvertrag und Zeitreihen; darüber Android-Module für Sensoren, Aufzeichnung, Datenhaltung, Sicherung und Oberfläche.
- **Tests:** Parser und Berechnungen gegen synthetische Referenzdaten und Handrechnungen (Referenzprogramme können denselben methodischen Fehler teilen). Emulator mit API 34 und Ziel-API für Rechte, Wiederherstellung und Oberfläche. Funk, Energie und Standort nur auf dem Gerät.

## 9. Build, Release, Installation

- **Prüfung bei jedem Push:** Lint, Formatierung, Unit- und Screenshot-Tests, Prüfsummen der Abhängigkeiten, Manifest-Prüfung.
- **Release** bei Tag `vX.Y.Z` aus geschützter Umgebung: Das Signaturgeheimnis steht nur dem Release-Job zur Verfügung, Actions sind auf Commits festgelegt. Vor der Veröffentlichung werden Signatur, Manifest, Datei und Fingerabdruck geprüft.
- **Kanäle:** Stable und Nightly haben getrennte App-IDs und Schlüssel, je Kanal monoton steigende Versionsnummern und eindeutige Dateinamen, damit Obtainium sie sicher trennt. Daten wechseln zwischen den Kanälen nur über Sicherung und Wiederherstellung bei passender Schemafassung.
- **Vertrauensanker:** Je Kanal sind erwartetes Zertifikat und Obtainium-Filter dokumentiert. Der Fingerabdruck steht im README; eine unabhängige Kopie liegt lokal beim Projektinhaber. Eine Prüfsumme aus demselben Release ersetzt ihn nicht. Release-Tags sind geschützt.
- **Signaturschlüssel:** zwei Offline-Kopien, deren Lesbarkeit durch eine Wiederherstellungsprobe bestätigt ist. Geht der Schlüssel verloren, sind Updates nur per Neuinstallation und Wiederherstellung möglich.

## 10. Abgrenzung

Nicht Teil des Projekts: Cloud, Konten, soziale Funktionen, Plangenerierung und Coaching, medizinische Aussagen, Ampeln für Verletzung oder Erholung, Smartwatch-App, eingebettete Karte mit Kartenmaterial.

## 11. Etappen

Der MVP endet mit Etappe 3. Er gilt als erreicht, wenn folgender Weg durchläuft: Ein exportierter Plan wird lokal verschoben, ein Kraft- und ein Geh-Lauf-Training werden absolviert und eine Eingabe korrigiert; danach wird der Plan extern geändert, erneut importiert und im Soll-Ist geprüft; schließlich wird alles auf einer frischen Installation wiederhergestellt. Dort müssen Ist-Daten, Korrekturen, Soll-Fassungen und ein erneuter Import gegen die alte Basis weiter funktionieren. Was dieser Weg nicht braucht, ist als Ausbau markiert.

| Etappe | Inhalt | Abnahme |
|---|---|---|
| 0 | Projektgerüst, Pipeline, signiertes Release über Obtainium; Planvertrag und Datenformat an zwei synthetischen Wochen | Update erhält Daten; Stable und Nightly sauber getrennt; die drei Importfälle aus 3.5 liefern die dort genannten Ergebnisse; identischer Zweitimport ändert nichts |
| 1 | Gurt über Polar-SDK mit Rohdaten (HF, RR, EKG, Beschleunigung), Aufzeichnungsdienst, Ausdauer indoor und outdoor, Zeitintervalle mit Ansage, manuelles Nachtragen, GPX an OsmAnd, Sicherung und Wiederherstellung | mehrstündige Einheit mit Trennung und Sperre; gemessener Speicher- und Akkubedarf je Stunde; Abbruchtest hält die 5-s-Zusage bei geringer Datenrate, unter Last und während des Verdichtens; voller Speicher und Neustart getrennt geprüft; Wiederherstellung auf frischer Installation |
| 1c | Vorgezogen aus 6, parallel zu 1: Morgenmessung mit versioniertem Protokoll, Ergebnis, Verlauf und Basislinie nach Methodenblatt | Methodenblatt mit Zahlenbeispielen; Messung mit gesperrtem Bildschirm und Abbruch am Gerät; Migration und Sicherung erfassen die neuen Tabellen |
| 2 | Kraftprotokoll mit Notizen, Übungskatalog, Vorlagen, Korrekturen, Import und Export von Kraftdaten | Einheit mit Supersatz, Dezimallast und Fehlbestätigung ohne Datenverlust; Rundlauf Export → Import ergibt denselben Bestand |
| 3 | einfache Ziele mit Meilensteinen, Pläne mit Phasen und Wochen vollständig in der App bearbeitbar, Planimport und -export, Start aus Plan, Soll-Ist, Wochenumfänge, Auswertungs-Export | der Weg wie oben, inklusive Wiederherstellung von Soll-Fassungen und Planrevisionen |
| 4 | Bereiche, Tests, Last, Benchmark-Verläufe, automatische Phasenbedingungen, Ausweichziele, Pausenverschiebung und interner H10-Speicher (5.1) | Methodenblatt mit Zahlenbeispiel je Methode. Am H10 außer Reichweite aufzeichnen, wieder verbinden, Übertragung unterbrechen und ohne Datenverlust oder Doppelimport wiederholen |
| 6 | Experimentelle DFA-α1-Auswertung mit Rampentest | – |

Etappe 5 entfällt (Entscheidung vom 16.12.2026). Die optionale Etappe 6 behält ihre Nummer.

**Frühe Versuche** (Details und Bestehenskriterien in [`docs/review/01-astra-review.md`](review/01-astra-review.md)):

1. Planvertrag mit zwei synthetischen Wochen, inklusive absichtlich falscher Einheit und erfundener ID.
2. Kleinst-App durch die gesamte Release-Kette, zwei Releases und eine Nightly über Obtainium.
3. Gurt am Zielgerät: zuordnen, trennen, sperren, mehrstündig aufzeichnen, RR-Rohwerte gegen einen Vergleichsparser.
4. Prozess mitten in der Aufzeichnung beenden.
5. Rundkurs mit Halt und Empfangslücke, GPX an OsmAnd.
6. Sicherung unter Störungen: Zugriff entzogen, Platz erschöpft, Datei abgeschnitten, falsche Passphrase.
7. Klickbarer Studio- und Laufablauf mit großer Schrift, Bildschirmleser, Sonne und feuchten Händen.

## 12. Offene Fragen

1. **Auswertungs-Export und Kraftdatenformat:** Die beschriebenen Standards gelten vorläufig und werden an den Musterdaten aus Etappe 0 erprobt.
2. **Nutzungskonzepte:** Die Beispielscreens sind im Grundsatz abgenommen; Feinheiten ergeben sich aus der Nutzung.

## 13. Risiken und ungeprüfte Annahmen

- **Gurt:** Die H10-Firmware 4.x führt verschlüsselte Kopplung ein. Ein erfolgreicher Verbindungstest mit einer anderen App belegt die Herzfrequenz, nicht die lückenlose Lieferung von RR-Werten. Geklärt wird das im frühen Versuch 3.
- **Plattform:** Verhalten von Vordergrunddiensten, hervorgehobenen Benachrichtigungen und Speicherschutz unter GrapheneOS ist nicht am Gerät geprüft. Android-Version und Build werden im Gerätetest festgehalten.
- **Bibliotheken:** Die Kombination der vorgesehenen Versionen ist nicht gebaut worden.
- **H10-Speicher** am Zielgerät mit der installierten Firmware erproben. Besonders wichtig sind das Wiederverbinden, ein bereits belegter Speicher und der erneute Abruf nach Abbruch.
- **Polar-SDK-Berechtigungen:** Das SDK meldet neben Internet auch zwei Begleitgeräte-Berechtigungen an. Alle drei werden derzeit entfernt; ob die Wiederverbindung im Hintergrund die beiden letzteren braucht, klärt Etappe 1.
- **Polar-SDK:** Die Lizenz ist an Bedingungen geknüpft und kündbar; ob das SDK EKG und Beschleunigung über Stunden lückenlos und mit vertretbarem Akkuverbrauch liefert, ist ungeprüft. Die Kapselung hinter einer eigenen Schnittstelle hält den Wechsel auf den Standard-Herzfrequenzdienst offen.
- **Umfang:** Vollständige Planbearbeitung in der App und Kraftdaten-Austausch vergrößern den MVP gegenüber v0.5 spürbar.
- **Produktkonventionen ohne Studienbeleg** sind als solche benannt und einstellbar: 7/42-Tage-Mittel, 5-%-Artefaktgrenze, 60-Tage-Fenster.
- **Umfang:** Auch der gekürzte MVP ist für eine Person mit KI-Unterstützung groß. Die Abnahmekriterien je Etappe sind der Schutz davor, dass Breite vor Zuverlässigkeit geht.
- Lizenzbewertungen sind keine Rechtsberatung.
