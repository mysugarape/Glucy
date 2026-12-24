# Diagnose beim automatischen Sensorwechsel (Testphase)

**Nur für die Testphase.** Die Diagnose-Schicht ist absichtlich von der
Funktion getrennt. Sie kann später vollständig entfernt werden, ohne den
Sensorwechsel-Fix anzufassen.

## Was gehört nur zur Diagnose?

Suche im Code nach `DIAGNOSE-TESTPHASE`. Alles, was dort markiert ist, ist
temporär:

- `Common/src/main/java/tk/glucodata/AutoSwitchDiag.kt` — die gesamte Datei.
  Schreibt die lokale Datei `logs/auto-switch-diag.log` (auch auf der Uhr),
  begrenzt auf ca. 128 KB.
- Aufrufe `AutoSwitchDiag.log(...)`, `AutoSwitchDiag.onPhoneContact(...)`,
  `AutoSwitchDiag.sendToPhone()` in:
  - `AutoSensorSwitch.kt`
  - `SensorOwnershipRuntime.kt`
  - `WearToggleSync.kt`
  - `MessageReceiver.kt`
  - `keeprunning.java`
  - `AutoSwitchAlarm.kt`
  - `WatchInterop.kt`
- Meldungspfad `AUTOSWITCH_DIAG` (`/autoswitch/diag`) in:
  - `WearMessagePath.kt` und `WearMessagePathManifestTests.kt`
  - `AndroidManifest.xml` (Handy + Uhr, `pathPrefix="/autoswitch"`)
  - `MessageSender.kt` (`sendDiag`)
  - `MessageReceiver.kt` (Zweig `AUTOSWITCH_DIAG`)
  - `AutoSwitchDiag.onWatchReport(...)` auf dem Handy
- Sende-Knopf auf der Uhr: Eintrag in
  `Common/src/wear/java/tk/glucodata/ui/screens/SettingsScreen.kt`
  („Sensorwechsel-Log senden“) und der String `auto_switch_diag_send`.
- Anzeige auf dem Handy: `LogType.AUTO_SWITCH` in
  `DebugSettingsScreen.kt`, `fileName()`/`exportName()`/`exportSource()` und der
  String `auto_switch_diag`.

**Nicht** nur Diagnose sind die neuen Bestätigungspfade
`SENSOR_HANDOFF_ACK` (`/sensorhandoff/ack`) und `TOGGLES_ACK`
(`/toggles/ack`), der Heartbeat, die Alarm-Weckung und der zuverlässige
Vordergrunddienst. Diese bleiben.

## Wie bekommt Dev die Logs?

1. Handy: Einstellungen → Debug-Protokolle → **Sensorwechsel-Diagnose**.
   Dort lesen, teilen oder speichern.
2. Uhr: Öffnet die Uhr die Einstellungen, gibt es **Sensorwechsel-Log senden**.
   Zusätzlich schickt die Uhr ihr Log automatisch an das Handy, sobald wieder
   Kontakt besteht (höchstens einmal pro Minute). Das Log bleibt auf der Uhr
   auch über einen Neustart erhalten.
3. Das Handy hängt das Uhr-Log an seine eigene Diagnose-Datei an
   (`--- Watch-Log von ... ---`). Deshalb reicht ein Teilen der Handy-Datei.

## Was steht drin?

- Schalter gesetzt/angewendet (Handy und Uhr), mit Uhrzeit.
- Senden und Bestätigen (ACK) von Sensor-Setup und Schalterzustand, inklusive
  Wiederholungen.
- Heartbeat gesendet/fehlgeschlagen, Discovery-Auffrischung, Peer-Reports,
  Erreichbarkeit und `peerGone`.
- Reconcile-Entscheidungen pro Sensor (`shouldRead`, `release`, `resume`,
  `nudge`), Bluetooth-Zustand, Anzahl erkannter Knoten.
- Vordergrunddienst-Start (angefragt/gestartet/fehlgeschlagen) und Weckalarm.

## Wie wird es wieder entfernt?

1. Mit `grep -rn "DIAGNOSE-TESTPHASE" Common/src` alle markierten Stellen
   finden und die Aufrufe/Kommentare entfernen.
2. `AutoSwitchDiag.kt` löschen.
3. Den Pfad `AUTOSWITCH_DIAG` entfernen aus `WearMessagePath.kt`,
   `WearMessagePathManifestTests.kt`, `MessageSender.kt` (`sendDiag`),
   `MessageReceiver.kt` und beiden Manifesten (`pathPrefix="/autoswitch"`).
4. Den Knopf in `SettingsScreen.kt` samt `auto_switch_diag_send` und
   `LogType.AUTO_SWITCH` in `DebugSettingsScreen.kt` samt `auto_switch_diag`
   entfernen. Die Datei `logs/auto-switch-diag.log` kann auf den Geräten
   gelöscht werden.

Stand: Bestätigung, Heartbeat, Weckalarm und Diagnose sind eingebaut; der
Gerätetest durch Dev steht aus. Buildstand: 2026-12-24.
