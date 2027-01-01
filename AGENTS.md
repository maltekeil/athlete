# Athlete

## Jede fertige App-Änderung sofort als Stable veröffentlichen

Zu jedem abgeschlossenen Arbeitsstand mit App-Änderungen gehört im selben Auftrag eine neue stabile Version. Das gilt auch für kleine Korrekturen. Ohne Rückfrage veröffentlichen, sobald die Änderungen fertig sind und die Prüfungen bestanden haben. Nur eine ausdrückliche abweichende Anweisung des Nutzers für den jeweiligen Auftrag setzt diese Regel aus.

Den Ablauf in [docs/RELEASING.md](docs/RELEASING.md#making-a-release) einhalten.

1. Änderungen auf `main` bringen und die CI für genau diesen Stand prüfen.
2. Die nächste freie Version wählen und den geprüften Stand taggen. APKs ausschließlich über GitHub Actions bauen lassen.
3. Die Veröffentlichung bis zum Abschluss begleiten und deutsche Versionshinweise ergänzen.
4. Den veröffentlichten Download mit Prüfsumme, Signatur, App-ID, Version, Berechtigungen und Herkunft prüfen. In der Abschlussantwort das Stable-Release verlinken.

Bei Fehlern die Ursache beheben und die Veröffentlichung fortsetzen. Bleibt ein Hindernis bestehen, den offenen Release und den konkreten Grund melden.
