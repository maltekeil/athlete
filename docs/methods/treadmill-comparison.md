# Zwei Laufbandtests vergleichen

Öffne eine abgeschlossene Aufnahme mit gemessenem Laufbandtempo. Direkt über **Geräteverlauf · Tabelle und CSV** liegt **Laufbandtests vergleichen**. A ist die geöffnete Aufnahme. Für B schlägt Athlete den letzten früheren Lauf mit Bandtempo vor, sonst den neuesten anderen. Über **Andere Aufnahme wählen** kannst du weiter zurückgehen.

Tempo, Steigung und Puls haben eine gemeinsame Zeitachse. Tippe auf eine Kurve, um A und B in derselben Sekunde abzulesen. Zoomen und Verschieben wirken auf alle Diagramme. Die Zeit läuft ab dem jeweiligen Aufnahmestart inklusive Pausen. Starte die Aufzeichnung für wiederholte Tests möglichst an der gleichen Stelle im Ablauf. Ein längeres Aufwärmen verschiebt alle folgenden Stufen.

- Tempo und Steigung stammen aus den empfangenen Laufbanddaten. Die Zeit ist der Empfangszeitpunkt in Athlete. Vorgaben, GPS, Laufsensoren und QR-Zusammenfassungen liefern hier keine Ersatzwerte.
- Puls kommt aus der Pulsaufzeichnung. Ungültige Werte, gemeldeter Kontaktverlust und Messungen außerhalb aktiver Zeiten bleiben außen vor.
- Mehrere Messwerte derselben Größe in einer Sekunde ergeben einen Mittelwert. Sekunden ohne Messung bleiben leer. Ein gemessener Stillstand zählt als 0 km/h.
- Die Tabelle mit CSV-Export fasst je zwei Minuten ab Aufnahmestart zusammen. Das sind feste Zeitabschnitte. Ob das Tempo darin einer tatsächlichen Stufe entspricht, zeigt die Kurve. Bis zur letzten vollen Sekunde des kürzeren Laufs zählt pro Messgröße nur eine Sekunde, in der beide Aufnahmen Werte haben. Die Tabelle nennt diese Anzahl separat für jede Messgröße. Ein niedriger Wert begrenzt die Aussagekraft des Mittelwerts. Komplett leere Abschnitte entfallen.

Der Vergleich liest lokale Aufnahmen. Er stellt keine Verbindung zum Laufband her. Die CSV enthält die Startzeiten beider Aufnahmen in UTC und wird nur auf Anforderung gespeichert.
