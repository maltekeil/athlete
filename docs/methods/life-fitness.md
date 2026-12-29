# Life Fitness in Athlete

## Am eigenen freien Laufband

**Start → Hack Laufband**. Das Band im manuellen Modus selbst bedienen. Athlete sucht zwölf Sekunden lang, verbindet sich, protokolliert und startet den Indoor-Lauf. Android kann beim ersten Mal nach Berechtigungen fragen. Die Taste ist verfügbar, solange keine Aufnahme läuft.

- Bei mehreren möglichen Geräten das eigene Band antippen. Athlete wählt nur dann automatisch, wenn genau ein verbindbares FTMS-Gerät sichtbar ist, es auch FE13 ankündigt und sein Signal mindestens −65 dBm erreicht. Das sind Indizien, keine sichere Geräteidentifikation. Bei falscher Zuordnung zurückgehen.
- Wenn die Konsole keine Werte sendet und die passenden Life-Fitness-Meldekanäle bereitstehen, versucht Athlete einmal das unten beschriebene erfundene Testprofil. Eine Rückfrage am Band kann erforderlich sein. Bei ausbleibenden Daten kann die Aufnahme ohne Tempo weiterlaufen.
- Nach dem Training auf **Start → Bluetooth-Protokolle exportieren** tippen und die Textdatei speichern. Auch eine erfolglose Suche lässt sich exportieren. Die Datei kann eigene Pulswerte und Konsoleninformationen enthalten.
- Nur **Hack Laufband** sichert bis zu zwölf Suchberichte und drei Verbindungsberichte für je 24 Stunden ab Versuchsbeginn im privaten App-Speicher außerhalb der Android-Sicherung. Die App überträgt sie nicht automatisch. Beim App-Wechsel und am Ende eines Versuchs sichert sie den Stand. Bei abruptem Prozessende können die letzten Sekunden fehlen. Abgelaufene Berichte werden beim nächsten Zugriff oder während des Betriebs entfernt.
- Unter dem Export löscht **Verlauf löschen** die lokalen Berichte und beendet den Mitschnitt des laufenden Versuchs. Bereits exportierte Dateien bleiben bestehen. Die Diagnose der regulären manuellen Verbindung bleibt nur im Arbeitsspeicher.
- Für einen geführten Test direkt **Start → Tests → Neue Rampe aufnehmen** wählen. Bei Laufen drinnen steht dort **Laufband verbinden**. Die manuelle Verbindung sendet ein Gastprofil nur auf gesonderten Tipp. Die Auswertung liegt unter **Start → Tests → Aufnahme auswerten**.

Der Suchbericht enthält die Geräteanzahl und für verbindbare FTMS-Geräte die Signalstärke und das FE13-Merkmal. Namen und Adressen der Umgebung bleiben draußen. Athlete verbindet sich jeweils mit einem Trainingsgerät. Bei erfolgreichem Empfang zeigt **Geräteverlauf · Tabelle und CSV** in der beendeten Bewegung die zeitbezogenen Werte. Die Stufenmarken im geführten DFA-Test beschreiben das Soll. Die App sendet keine Geschwindigkeits-, Steigungs-, Start- oder Stoppbefehle.

## Protokoll und Grenzen

Die reguläre Verbindung abonniert zuerst den Messkanal nach [Bluetooth SIG FTMS 1.0](https://www.bluetooth.com/specifications/specs/fitness-machine-service-1-0/). Die Konsole entscheidet, ob sie sendet. Der Diagnosezähler trennt vollständige Messwerte, Fragmente und unlesbare Nachrichten. Danach fragt Athlete unterstützte Merkmale (2ACC), Trainingsstatus (2AD3), Hersteller, Modell und Firmware nacheinander ab und abonniert verfügbare Statusmeldungen (2AD3, 2ADA). Ein Timeout beendet die optionalen Abfragen. Das Messabo bleibt bestehen.

Das Vorhandensein der beiden Dienste fb694b90 und fb694b91 deutet auf LFOpen2 hin. Der experimentelle Gastversuch wird nur bei einem wartenden Laufband mit beiden abonnierten Meldekanälen angeboten. Grundlage für die Zuordnung sind die veröffentlichten [UUIDs](https://github.com/HomoLand/OHealthConnect/blob/0b768bc2760c22c451d8b6782b730b6f1db5559f/app/src/main/java/io/github/homoland/ohealthconnect/device/ftms/FtmsUuids.kt) und die [Interoperabilitätsarbeit an LFOpen2](https://github.com/HomoLand/OHealthConnect/blob/0b768bc2760c22c451d8b6782b730b6f1db5559f/app/src/main/java/io/github/homoland/ohealthconnect/device/ftms/vendor/LifeFitnessPlugin.kt). Die hier getestete reduzierte Feldmenge ist eine Hypothese. Eine positive Konsolenantwort bestätigt noch keinen Datenstrom.

- **Gast testen** überträgt den festen Namen „Athlete Gast“ und metrische Einheiten nach Rückmeldung der Konsole.
- **Testprofil senden** ergänzt vier synthetische Konstanten (35 Jahre, männlich, 70 kg, 175 cm). Berechnungen der Konsole mit diesen Angaben sind für personenbezogene Auswertungen ungeeignet.
- Beide Wege verwenden ausschließlich fest definierte Telegramme. Weder gespeicherte Profildaten noch persönliche Kennungen, Puls, E-Mail, Anmeldedaten oder Trainingsvorlagen werden aus Athlete übertragen. Bei Ablehnung, Fehler oder ausbleibender Bestätigung endet der Versuch. Verlangt ein Modell eine Herstelleranmeldung, bleibt diese außerhalb von Athlete. Der H10 kann unabhängig davon selbst senden, siehe [Funkeinstellungen](h10-radio.md).
- Der optionale Mitschnitt bewahrt den Anfang und das Ende auf. Er erfasst maximal 64 Bytes je Messpaket, erfolgreiche Messungen höchstens einmal in fünf Sekunden. Statusmeldungen werden auf Codes reduziert. Das reguläre Trainingsprotokoll speichert die decodierten Messwerte unabhängig davon.

## Abschlusscode

In der regulären Laufkonfiguration unter **Life Fitness · Abschluss-QR** lässt sich ein Foto auswählen oder die URL einfügen. Die Vorschau liest lokal den Base64-Parameter r aus der beobachteten Form https://halo.fitness/q?t=c&amp;r=… und zeigt auch das vollständige JSON mit Kennungen. Zuordnung und Einheiten sind vorläufig. Der Link wird nicht aufgerufen. Es wird kein Training angelegt. Der [Hersteller](https://support.lifefitness.com/hc/en-us/articles/29866180846999-Life-Fitness-Connect-App-New-Connecting-to-Life-Fitness-Cardio-Equipment) unterscheidet Anmeldung zu Beginn und Zusammenfassung am Ende. Der bisher beobachtete Abschlusscode enthält keine Zeitreihe. Eine Zuordnung der Kennungen zu Gerät oder Sitzung ist offen.
