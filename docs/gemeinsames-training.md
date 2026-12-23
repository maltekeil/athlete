# Gemeinsames Training in Athlete

Ab Athlete 0.14.0 · Ein Training kann Bewegungen und Satzübungen enthalten. Die Anrechnung auf künftige Planvorgaben bleibt offen.

Die Übungszeilen, die Bestätigung direkt unter dem Satz und der gemeinsame Pulsschalter fürs Krafttraining sind ab Athlete 0.16.0 verfügbar.

## Im Studio

1. **Training starten** öffnen. Für das Laufband **Bewegung aufzeichnen** und **Drinnen** wählen. Die Rolle „Aufwärmen“ und der Pulsschalter gehören zu diesem Durchgang. Für ein Satztraining direkt eine Übung auswählen.
2. Nach dem Lauf **Übung beenden und weiter** wählen. Unter **Gerätewerte** lassen sich Strecke, mittlere Geschwindigkeit und Leistung eintragen. Angaben sind freiwillig. Eine eingetragene Strecke hat Vorrang. Bei fehlender Strecke lässt sich aus Geschwindigkeit und aktiver Dauer eine Strecke berechnen.
3. Eine Satzübung hinzufügen. Bei mehreren Übungen auf den Namen in der Liste tippen, um die Eingabe zu sehen. Die Uhr läuft für die bisherige Übung weiter. **Parallel öffnen** hält beide Übungen aktiv. Mit **Parallel hinzufügen** kann man auch eine neue Übung dazunehmen. Zum Wechseln **Hiermit weiter**, **Allein weiter**, **Übung beginnen** oder **Übung beenden** verwenden.
4. Zum Auslaufen eine weitere Bewegung hinzufügen. Für denselben Sport entsteht ein weiterer Durchgang mit eigenem Programm und eigenen Gerätewerten. Zu jeder Zeit läuft höchstens eine Bewegungsaufzeichnung. Die Aufzeichnung vor einem Wechsel zu einer anderen Bewegung beenden.
5. **Training beenden** schließt die Einheit. Die Gesamtnotiz und die Anstrengung bleiben freiwillig. Eine Bewegung öffnet ihre Detailansicht mit Messkurve, Korrekturen und gegebenenfalls GPX. Gelöscht wird die ganze Einheit einschließlich ihrer Messreihen.

### Sätze eintragen

Für den ersten Satz schlägt Athlete die letzten Werte der Übung oder die Vorgaben der Vorlage vor. Danach übernimmt die Eingabe Last und Wiederholungen vom letzten bestätigten Satz dieser Übung. Waren es früher sechs Wiederholungen und heute drei, steht beim nächsten Satz wieder drei. Die sechs bleiben als Vergleich sichtbar. Wer **Sätze übernehmen** wählt, erhält die einzelnen Werte der übernommenen Folge und kann sie vorab bearbeiten.

Last und Wiederholungen in der Karte der Übung prüfen und direkt darunter **Satz bestätigen** antippen. Die Liste gleicht den zusätzlichen Platz nach dem Speichern aus. Die nächste Taste bleibt so unter dem Finger. Bei übernommenen Sätzen steht die Taste unter dem ersten offenen Satz. Bei parallelen Übungen hat jede Karte ihre eigene Eingabe, Uhr und Taste. Mehrere spät eingegebene Sätze ergeben keine künstlichen Satzanfänge. Die Gewichtseinheit Kilogramm steht unter **Kraftdaten → Einstellungen**. Negative Lasten für Unterstützung bleiben möglich.

## Live-Anzeige und Trainingsgeräte ab 0.15.0

Unter **Training starten → Bewegung aufzeichnen → Trainingsgerät verbinden** eine Konsole auswählen. Athlete wechselt zu **Drinnen**. Die Vorschau zeigt die aktuellen Werte der Konsole. Die App liest FTMS-Laufbänder und Indoor-Bikes sowie Laufsensoren mit RSC. Sie sendet keine Steuerbefehle. Die Verbindung ist auch während einer laufenden Indoor-Bewegung möglich. Der Brustgurt bleibt die Quelle für den Puls.

Die aufgezeichnete Strecke beginnt beim ersten Messwert mit null. Nach einer Pause, einer erneuten Verbindung oder mindestens fünf Sekunden ohne Messwert beginnt die Zählung beim nächsten Wert wieder. Die bisherige Strecke bleibt erhalten. Fehlt der Streckenzähler, nutzt Athlete die Geschwindigkeiten aufeinanderfolgender Messungen. Eine manuelle Streckenkorrektur hat Vorrang. Nach dem Widerruf gilt wieder die gemessene Strecke. Die Rechnung aus eingegebener mittlerer Geschwindigkeit und aktiver Dauer greift erst, wenn keine Strecke vorliegt.

Bei eingeschalteter Pulsmessung steht die Zielzone zunächst auf **Zone 2**. Antippen ändert das Ziel für den laufenden Abschnitt. Die gespeicherten Grenzen bleiben erhalten. Bei einem Signalverlust verschwinden der aktuelle Puls und die Abweichung vom Ziel. **Bildschirm anlassen** gilt nur für die sichtbare Live-Ansicht und ist anfangs ausgeschaltet.

## Was die Uhren zählen

| Beispiel | Gesamt | In Übungen | Kraft | Laufen | Wechsel |
|---|---:|---:|---:|---:|---:|
| Lauf 0–20, Kraft A 25–55 und B 40–70 | 70 min | 65 min | 45 min | 20 min | 5 min |
| Zehn Minuten Auslaufen anschließend | 80 min | 75 min | 45 min | 30 min | 5 min |

Die Gesamtuhr läuft vom Beginn bis zum Abschluss. Die Übungszeit ist die Vereinigung der aktiven Zeitfenster. Satzpausen innerhalb eines laufenden Fensters gehören dazu. Lücken zwischen Übungen sind Wechsel. Die Übersicht fasst Pausen und technische Unterbrechungen zusammen. Bewegungsprogramme teilen die Zeit weiterhin nach Bewegungsart auf. Bei einer Anstrengung von 6 ergeben 65 Übungsminuten eine subjektive Last von 390. Zeit und Anstrengung fließen pro Training einmal ein. Alle Durchgänge verwenden für den Wochenumfang den lokalen Starttag des Trainings.

**Puls im Krafttraining** gilt nach dem Umschalten für die laufende Einheit, auch beim Gerätewechsel und bei parallelen Sätzen. **Training pausieren** unterbricht die Messung, **Training fortsetzen** setzt sie mit derselben Wahl fort. Eine neue freie Krafteinheit startet ohne Puls. Vorlagen können den Anfangswert vorgeben. Bewegungen haben einen eigenen Schalter, der zunächst auf An steht. Bei laufender Messung zeigt die Titelleiste den aktuellen Puls oder **Signal fehlt**.

Ein reiner Pulsabschnitt zählt weder als Lauf noch für dessen Zonen. Bei parallelen Übungen bleibt die Kurve gemeinsam. Die Markierung **Ab jetzt** setzt einen Schwerpunkt im Zeitfenster. Die Eingabezeit eines Satzes löst keine Pulsmessung aus. Ein getrennter Abschnitt und ein fehlendes Signal bleiben als Lücke sichtbar.

## Vorlagen und Termine

Unter **Training starten → Vorlagen und Trainingstermine** lassen sich Bewegungen, Satzübungen und die Übungen einer bestehenden Satzvorlage in einer Reihenfolge zusammenstellen. Ein Datum ist optional. Mehrere lokale Termine mit Komma trennen. Die Startseite zeigt heutige Termine, der Kalender alle Termine. Beim Start speichert Athlete eine eigene Kopie der Vorgaben. Änderungen am Original und das Löschen der Vorlage wirken sich auf diese Kopie nicht aus.

Der Kalender zeigt einen angelegten Termin und die tatsächliche Einheit separat. Die App bewertet für diese Termine weder Erfüllung noch Abweichung. Es gibt keine neue Regel zur Anrechnung auf Wochenvorgaben. Die bisherigen, getrennt importierbaren [Planrevisionen](formats/plan-format.md) bleiben erhalten.

Für den Austausch gibt es ein [Beispiel](formats/training-routines-v2.example.json) und ein [JSON-Schema](formats/training-routines-v2.schema.json). Das Format `athlete-training-routines` mit `version: 2` überträgt Vorlagen samt Terminen als eigenständige Kopien. Die Reihenfolge und der Index unterscheiden auch wiederholte Übungen. Beim Import erzeugt Athlete neue lokale IDs. Ein erneuter Import erzeugt weitere Kopien. Das vermeidet ein unbeabsichtigtes Überschreiben lokaler Vorlagen. Änderungen werden nicht automatisch zwischen Geräten zusammengeführt.

- Eine Datei umfasst maximal 2.000.000 Bytes, 500 Vorlagen, 200 Übungen und 730 unterschiedliche lokale Daten pro Vorlage.
- Pro Eintrag gibt es entweder `exercise` und `sets` oder `sport`. Beim Satz gelten die bekannten Messprofile. `loadMilli` verwendet Gramm oder Tausendstel einer Gerätestufe. Eine negative Zusatzlast steht für Unterstützung. Eigene Übungen müssen im Zielkatalog vorhanden sein.
- Bewegungen unterstützen `RUNNING`, `WALKING`, `CYCLING`, `OTHER` und `ROWING`. `ROWING` bezeichnet hier das Rudergerät drinnen. Ein Programm wie `run 1200` empfiehlt 20 Minuten Laufen. Das Programmende allein stoppt keine Aufzeichnung.
- Unbekannte Versionen, fehlerhafte Felder, ungeeignete Profile und ungültige Programme verhindern die Übernahme. Erst nach der Vorschau wird die gesamte Auswahl in einer Transaktion gespeichert.
- Enthält der Auswertungszeitraum gemeinsame Aufzeichnungen, verwendet der [Bericht](formats/evaluation-format.md) die Kennung `athlete-evaluation/2`. Das Feld `sections` enthält die geordneten Bewegungen. Die Felder `activeSeconds`, `strengthSeconds` und `transitionSeconds` des Trainings beschreiben Übungszeit, Kraftzeit und Wechselzeit. Die Auswahl von Notizen, Kennzahlen und Standort gilt auch für Untereinträge.

## Migration und Sicherungen

Room 15 ergänzt drei Tabellen. `training_part` verknüpft eine Aufzeichnung eindeutig mit dem gemeinsamen Kopf in `strength_workout`. `training_span` speichert die aktiven Satzfenster, den Pulswunsch, die Markierung und explizite Pausen. `training_routine` enthält sowohl Vorlagen als auch die beim Start angehefteten Kopien. Bestehende Trainings bleiben jeweils eine Einheit mit ihrer bisherigen Art und ID. Es gibt keine zeitliche Heuristik und keine automatische Zusammenführung. Altbestände ohne Einzelzeiten behalten die bisherige Dauer.

Jeder Bewegungs- oder Pulsabschnitt behält seine eigenständige Sequenz für Ereignisse, Messwerte und Rohdateien unter `raw/<session-id>/`. Die gemeinsame Ansicht liest die Pulswerte nach Trainings-ID und UTC. Rohdaten werden weder beim Wechsel noch für parallele Übungen dupliziert. Das [Diagnosewerkzeug](backup-inspection.md) kennt die Zuordnungen.

Für die vollständige Übertragung ist die [Vollsicherung](formats/backup-format.md) vorgesehen. Das Archivformat bleibt bestehen. Ältere Sicherungen werden mit ihrem Ursprungsschema aufgebaut, geprüft, migriert und erneut geprüft. Die Vorschau zählt Aufzeichnungen plus Trainingsköpfe abzüglich der zugeordneten Aufzeichnungen. Das Kraft-JSON v1 lässt Einheiten mit Aufzeichnungen aus. Das Kraft-CSV enthält deren Satzwerte als Auszug. Eine Rückkehr zur vorherigen App-Version erfordert eine Sicherung aus der Zeit vor dem Update. Später erfasste Daten wären darin nicht enthalten.
