# Herkunft und Änderungen

Diese App ist eine geänderte Fassung von **Fossify Clock**.

| | |
|---|---|
| Vorlage | <https://github.com/FossifyOrg/Clock> |
| Stand | Zweig `main`, Commit `f4ea4ce880d5ccbac848a7f381ba7f55bb68262d` vom 25.12.2026, letzte Fassung davor 1.6.0 |
| Lizenz | GNU General Public License, Version 3, Text in [LICENSE](LICENSE). Geprüft am 29.12.2026 im Repo der Vorlage |
| Urheber | Tibor Kaputa und Mitwirkende (Simple Clock, ab 2018, seit 13.10.2019 unter GPL-3.0), Fossify und Mitwirkende (ab 2024) |

Die übernommenen Dateien enthielten keine eigenen Copyright-Zeilen. Wer was geschrieben hat, steht in der Git-Historie, sie ist hier vollständig enthalten.
Die ganze App steht unter der GPL-3.0. Es gibt keine Gewährleistung.

Unsere Änderungen stehen unter der GNU General Public License, **nur Fassung 3** (GPL-3.0-only).

**Namen und App-Symbole von Reis wie Nudel** sind Kennzeichen: „Reis wie Nudel“, das Symbol dieser App (`ic_launcher*`) und die Namen und Symbole unserer anderen Apps (`app/src/main/res/drawable-nodpi/app_*.webp`). Nach Abschnitt 7 Buchstabe e der GPL geben wir keine Rechte, sie als Kennzeichen zu nutzen. Wer die App ändert und weitergibt, nimmt bitte einen eigenen Namen und ein eigenes Symbol.

Der Name Fossify, das Logo und die Spendenlinks gehören nicht zu dieser App. Fossify hat mit ihr nichts zu tun.

## Was sich geändert hat, 29.12.2026

- **Neu geschrieben:** die Oberfläche in Jetpack Compose, mit der Optik von Reis wie Nudel als Git-Untermodul `optik/` (GPL-3.0-only). App-Symbol, Name, Paket-ID (`de.reiswienudel.wecker`) und der eingebaute Weckton.
- **Geändert:** Weckzeiten, Klingeln, Neustart, Timer, Stoppuhr, Datenbank, Mitteilungen, Manifest, Texte, Bau. Jede Datei aus der Vorlage nennt oben ihre Herkunft und was sich geändert hat.
- **Entfernt:** Weltuhr, Widgets, Export und Import, Farbauswahl, bunte App-Symbole, Hinweis zehn Minuten vor dem Wecken, Wecker aus anderen Apps stellen, `org.fossify:commons`, EventBus,
  alle Übersetzungen außer Deutsch und Englisch, `.github`, `.fossify`, `fastlane`, `graphics` und die Prüfregeln von detekt. In der Historie sind sie weiter zu finden.

**Dazugekommen am 31.12.2026:** laufende Uhr auf der Wecker-Seite und als Widget, Menü am App-Symbol, Links zu unseren anderen Apps.

Alle Bestandteile und ihre Lizenzen: [docs/lizenzen.md](docs/lizenzen.md). Die Änderungsliste der Vorlage: [docs/vorlage-changelog.md](docs/vorlage-changelog.md).
