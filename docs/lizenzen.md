# Was in der App steckt

Geprüft am 29.12.2026 am ersten Bau (`releaseRuntimeClasspath`): 114 Bibliotheken, laut ihren POM-Dateien alle Apache-2.0.
Neu nachsehen: `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`

| Bestandteil | Fassung | Lizenz |
|---|---|---|
| Fossify Clock | Commit `f4ea4ce8` | GPL-3.0 |
| [Optik](https://github.com/baerenmarke90/optik) (`optik/`) | `ee4e9d9` | GPL-3.0-only, unser Code |
| Jetpack Compose, Activity, Lifecycle, Navigation, Room, Core | BOM 2026.12.00, 1.13.0, 2.11.1, 2.10.2, 2.8.5, 1.19.0 | Apache-2.0 |
| Kotlin, Coroutines | 2.4.21, 1.11.0 | Apache-2.0 |
| Kommt damit mit: AndroidX SQLite, kotlinx-serialization, JetBrains Annotations, Guava `listenablefuture`, JSpecify | 2.6.2, 1.7.3, 23.0.0, 1.0, 1.0.0 | Apache-2.0 |
| Lucide-Symbole, die meisten in `optik/`, zehn in der App (`ic_hourglass`, `ic_stopwatch`, `ic_vibrate`, `lucide_*`) | 1.92.0 | ISC, einzelne aus Feather unter MIT |
| Weckton | eigene Rechnung, `tools/weckton.py` | GPL-3.0, unser Code |
| App-Symbol | eigene Zeichnung | GPL-3.0 mit Vorbehalt, siehe [NOTICE.md](../NOTICE.md) |
| Schriften | keine, es gilt die des Handys | |

Apache-2.0, ISC und MIT vertragen sich mit der GPL-3.0. `org.fossify:commons` und alle anderen Bibliotheken der Vorlage sind entfernt.

## Was die GPL-3.0 verlangt, sobald die App an andere geht

- Der vollständige Quellcode zu genau dieser Fassung, samt `optik/`, unter GPL-3.0. Er liegt dann unter <https://github.com/baerenmarke90/wecker>. Bis er dort steht, bekommt niemand die App.
- In der App: Herkunft, Lizenz, fehlende Gewährleistung und der Weg zum Quellcode. Alles da.
- Ein privates Repo und Tests auf eigenen Geräten lösen nichts davon aus.
