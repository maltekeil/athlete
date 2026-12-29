# Life Fitness in Athlete

## Kurzer Test am Laufband

1. Vor dem Training an einer freien Konsole **Trainingsgerät verbinden** öffnen, für eine Fehlersuche **BLE-Mitschnitt für diese Verbindung** einschalten und gezielt das eigene Gerät auswählen. Bei mehreren gleichnamigen Geräten zuerst die Zuordnung klären. Die Signalstärke allein reicht dafür nicht.
2. Wenn die Messwerte ausbleiben und die Life-Fitness-Tasten erscheinen, optional **Testprofil senden** wählen. Nur an der eigenen freien Konsole im manuellen Modus testen. Falls die Konsole nachfragt, die Angaben prüfen. Bei Ablehnung normal weitertrainieren. Es gibt keinen automatischen zweiten Versuch.
3. Das Training in Athlete und an der Konsole starten. Während des Trainings ist keine Bedienung der Diagnose nötig. Tempo und Steigung nur an der Konsole einstellen.
4. Nach dem Beenden in **Profil → Letzte Bluetooth-Versuche** die Diagnose kopieren. Der normale Bericht enthält Paket- und Fehlerzähler, Statuscodes, Funktionsbits und die Dienstliste. **Diagnose mit Rohdaten kopieren** enthält zusätzlich Geräteinformationen und Stichproben mit potenziell persönlichen Messwerten wie Puls. Vor dem Teilen prüfen. Der Verlauf hält die letzten drei Versuche im Arbeitsspeicher bis zum Löschen oder Prozessende. Eine Kopie in der Android-Zwischenablage ist unabhängig davon.

Bei erfolgreichem Empfang zeigt **Geräteverlauf · Tabelle und CSV** in der beendeten Bewegung die zeitbezogenen Werte. Für den Vergleich mit früheren Stufentests zählen die tatsächlich empfangenen Geschwindigkeiten und Steigungen. Geplante Wechsel im geführten DFA-Test beschreiben das Soll. Die App sendet keine Geschwindigkeits-, Steigungs-, Start- oder Stoppbefehle.

## Protokoll und Grenzen

Die reguläre Verbindung abonniert zuerst den Messkanal nach [Bluetooth SIG FTMS 1.0](https://www.bluetooth.com/specifications/specs/fitness-machine-service-1-0/). Die Konsole entscheidet, ob sie sendet. Der Diagnosezähler trennt vollständige Messwerte, Fragmente und unlesbare Nachrichten. Danach fragt Athlete unterstützte Merkmale (2ACC), Trainingsstatus (2AD3), Hersteller, Modell und Firmware nacheinander ab und abonniert verfügbare Statusmeldungen (2AD3, 2ADA). Ein Timeout beendet die optionalen Abfragen. Das Messabo bleibt bestehen.

Das Vorhandensein der beiden Dienste fb694b90 und fb694b91 deutet auf LFOpen2 hin. Der experimentelle Gastversuch wird nur bei einem wartenden Laufband mit beiden abonnierten Meldekanälen angeboten. Grundlage für die Zuordnung sind die veröffentlichten [UUIDs](https://github.com/HomoLand/OHealthConnect/blob/0b768bc2760c22c451d8b6782b730b6f1db5559f/app/src/main/java/io/github/homoland/ohealthconnect/device/ftms/FtmsUuids.kt) und die [Interoperabilitätsarbeit an LFOpen2](https://github.com/HomoLand/OHealthConnect/blob/0b768bc2760c22c451d8b6782b730b6f1db5559f/app/src/main/java/io/github/homoland/ohealthconnect/device/ftms/vendor/LifeFitnessPlugin.kt). Die hier getestete reduzierte Feldmenge ist eine Hypothese. Eine positive Konsolenantwort bestätigt noch keinen Datenstrom.

- **Gast testen** überträgt den festen Namen „Athlete Gast“ und metrische Einheiten nach Rückmeldung der Konsole.
- **Testprofil senden** ergänzt vier synthetische Konstanten (35 Jahre, männlich, 70 kg, 175 cm). Berechnungen der Konsole mit diesen Angaben sind für personenbezogene Auswertungen ungeeignet.
- Beide Wege verwenden ausschließlich fest definierte Telegramme. Weder gespeicherte Profildaten noch persönliche Kennungen, Puls, E-Mail, Anmeldedaten oder Trainingsvorlagen werden aus Athlete übertragen. Bei Ablehnung, Fehler oder ausbleibender Bestätigung endet der Versuch. Verlangt ein Modell eine Herstelleranmeldung, bleibt diese außerhalb von Athlete. Der H10 kann unabhängig davon selbst senden, siehe [Funkeinstellungen](h10-radio.md).
- Der optionale Mitschnitt bewahrt den Anfang und das Ende auf. Er erfasst maximal 64 Bytes je Messpaket, erfolgreiche Messungen höchstens einmal in fünf Sekunden. Statusmeldungen werden auf Codes reduziert. Das reguläre Trainingsprotokoll speichert die decodierten Messwerte unabhängig davon.

## Abschlusscode

Unter **Life Fitness · Abschluss-QR** lässt sich ein Foto auswählen oder die URL einfügen. Die Vorschau liest lokal den Base64-Parameter r aus der beobachteten Form https://halo.fitness/q?t=c&amp;r=… und zeigt auch das vollständige JSON mit Kennungen. Zuordnung und Einheiten sind vorläufig. Der Link wird nicht aufgerufen. Es wird kein Training angelegt. Der [Hersteller](https://support.lifefitness.com/hc/en-us/articles/29866180846999-Life-Fitness-Connect-App-New-Connecting-to-Life-Fitness-Cardio-Equipment) unterscheidet Anmeldung zu Beginn und Zusammenfassung am Ende. Der bisher beobachtete Abschlusscode enthält keine Zeitreihe. Eine Zuordnung der Kennungen zu Gerät oder Sitzung ist offen.
