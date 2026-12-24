# Glucy Watch-Build (Fork)

Dieser Fork von [ctqvva/Glucy](https://github.com/ctqvva/Glucy) erweitert die **Wear-OS-Uhr**. Die Handy-App-Oberfläche bleibt unverändert. Veröffentlicht werden hier eine test-signierte Wear-APK und die dazu passende **Glucy Handy-App (Fork)**, ebenfalls test-signiert. Beide APKs kommen aus demselben Build.

## Voraussetzung

- Die Uhr-App braucht eine **Handy-App mit gleichem Paketnamen und gleicher Signatur**. Der Wear-Datenkanal (Wearable Data Layer) verbindet nur Apps, die mit demselben Schlüssel signiert sind.
- Die offizielle Glucy-Handy-App von [ctqvva/Glucy](https://github.com/ctqvva/Glucy) ist mit einem anderen Schlüssel signiert. Sie kann deshalb **nicht** mit dieser test-signierten Uhr-App sprechen.
- Deshalb liegt im selben Prerelease die **Glucy Handy-App (Fork)** bei: `Glucy-Handy-App-Fork-1.3.4-Alpha.apk`. Das ist die normale Glucy-Handy-App aus diesem Fork mit unverändertem Funktionsumfang. Sie ist mit demselben Testschlüssel signiert wie die Wear-APK und hat denselben Paketnamen.
- Vor der Installation der Glucy Handy-App (Fork) die offizielle Glucy-App auf dem Handy deinstallieren (gleicher Paketname, anderer Schlüssel). Vorher Daten sichern. Danach in der Handy-App **Einstellungen → Uhren → Wear OS** einschalten. Ohne diesen Schalter sendet die Handy-App nicht an die Uhr.
- Die Uhr-App nutzt die Daten der Handy-App: Journal, Vorlagen, Mahlzeiten-Bibliothek, Alarm-Schwellen und Sensorstatus.
- Der Sensor bleibt mit der Handy-App verbunden. Die Uhr bekommt die Werte über die Handy-App. Der Sensor-Modus (Handy hält den Sensor oder Uhr/Standalone) wird nur in der Handy-App umgeschaltet. Standalone auf der Uhr bleibt optional.

## Installation der APK

1. Im Fork unter [Releases](https://github.com/mysugarape/Glucy/releases) die neueste `wear-v…`-Prerelease öffnen.
2. Die Datei `JugglucoNG-…-wear.apk` herunterladen.
3. Auf der Uhr **Entwickleroptionen** und **ADB-Debugging** (oder WLAN-Debugging) einschalten.
4. Uhr per USB oder WLAN mit dem Rechner verbinden und installieren:

   ```sh
   adb install -r JugglucoNG-1.3.4-Alpha-wear.apk
   ```

   Der Dateiname enthält die jeweilige Version.
5. Uhr-App öffnen und die Berechtigungen erteilen. Das Zifferblatt **Glucy-Zifferblatt** im Zifferblatt-Picker hinzufügen.

**Glucy Handy-App (Fork) (Pflicht für Werte auf der Uhr):**

1. Auf dem Handy die offizielle Glucy-App deinstallieren (gleicher Paketname, anderer Schlüssel). Daten vorher sichern.
2. Die Datei `Glucy-Handy-App-Fork-1.3.4-Alpha.apk` (die **Glucy Handy-App (Fork)**) aus derselben Prerelease installieren.
3. In der Handy-App **Einstellungen → Uhren → Wear OS** einschalten und den Sensor wie gewohnt mit der Handy-App verbinden.
4. Die Uhr zeigt jetzt die Werte der Handy-App („Handy hält den Sensor“).

Beide APKs sind test-signiert und kein Store-Release. Spätere Builds mit derselben Signatur aktualisieren die Installation.

## Uhr einrichten und prüfen

In der Handy-App unter **Einstellungen → Uhren → Wear OS** zeigt die Seite **Uhr einrichten** die Verbindung zur Uhr. Sobald die Wear-OS-Funktion eingeschaltet ist und die Uhr-App installiert ist, erkennt die Handy-App die Uhr über dieselbe Signatur und zeigt **Verbunden**. Die Seite prüft auch die installierte Uhr-App gegen die Glucy Handy-App (Fork). Für diese Fork-Builds sucht sie die passende Wear-APK im eigenen Fork-Release (`mysugarape/Glucy`) und lädt sie für die Installation per WLAN-ADB.

## Automatischer Sensorwechsel (Handy ↔ Standalone)

Die Funktion ist bereits in Glucy enthalten und in diesem Fork unverändert vorhanden. In der Handy-App unter **Einstellungen → Uhren → Wear OS → Erweitert** (bei getrennter Uhr auch auf der Übersicht) gibt es den Schalter **Sensor automatisch wechseln**. Er ist standardmäßig **aus**.

- Ist er **an**, bleiben die Sensordaten auf der Uhr hinterlegt. Das Handy liest den Sensor, solange es ihn erreicht. Geht das Handy außer Reichweite, übernimmt die Uhr den Sensor direkt (**Standalone**, „Uhr hält den Sensor“). Kommt das Handy zurück, übernimmt es wieder die Werte.
- Das klappt bei Sensoren, deren Einrichtung auf die Uhr übertragen werden kann: Managed-Sensoren (u. a. Libre 3, Sibionics, AiDex, Medtrum, Ottai) sowie Dexcom G7/ONE+. Bei klassischen nativen Libre-2-Sensoren ist die Einrichtung nicht übertragbar; dort bleibt der manuelle Modus in der Handy-App.
- **Sensor direkt mit der Uhr verbinden** bleibt optional und unabhängig davon. Standard bleibt der Empfang über die Handy-App.

## Zifferblatt-Einstellungen

Am Zifferblatt lange drücken und **Anpassen** wählen (oder Uhr → Einstellungen → Anzeige → Zifferblatt):

- **Akzentfarbe:** Cockpit-Blau, Mint, Bernstein, Rosé, Einfarbig
- **Ziffernverlauf:** Mint zu Gelb, Blau zu Violett, Bernstein zu Rot
- **Hintergrund:** Punktraster, Schlicht, Tiefblau
- **Always-on-Stil:** Gedimmt, Sparsam
- **Sekunden anzeigen:** an/aus
- **Wetter anzeigen:** an/aus
- **Punktraster anzeigen:** an/aus
- **Komplikationen:** Glukose, Glukosegrafik und Datum sind fest belegt. Akku, Schritte, IOB und COB sind belegbar. Die Glukoseanzeige zeigt bis zu drei Sensoren mit Pfeil; weitere stehen im Verlauf.

Das Zifferblatt kommt mit der Uhr-App über Watch Face Push und ist nicht als eigene APK zu installieren.

## Funktionen der Watch-Version

- **Journal:** Einträge mit Notiz, Bearbeiten, Zeitpunkt ändern, Mahlzeiten aus der Handy-Bibliothek übernehmen.
- **Vorlagen und Favoriten:** häufig genutzte Mengen auf der Uhr anlegen und löschen.
- **Sensor:** Die Uhr bekommt die Werte standardmäßig über die Handy-App. Der Standalone-Modus der Handy-App wird gespiegelt. Die Uhr zeigt, wer den Sensor hält.
- **Status:** Verbindung zum Handy, letzter Sync, Sensorstatus, Akku von Uhr und Sensor.
- **Statistik:** TIR (70–180), Durchschnitt und GMI für 24 Stunden, 7 Tage und 14 Tage.
- **Kachel:** drei Varianten – Wert mit Verlauf, großer Wert, Wert mit IOB/COB. Umschalten in den Uhr-Einstellungen.
- **Alarme:** Schwellen nur anzeigen; Bearbeiten bleibt in der Handy-App. Dazu Sensor-Ablauf und Wechselstelle.
- **Notizen:** Tastatur und Spracheingabe auf der Uhr.
- **Zifferblatt:** Glukose, Verlauf, IOB/COB und anpassbare Komplikationen.

Keine Bolus-Rechner und keine Dosierhinweise.

## Bekannte Grenzen

- Die Handy-App ist Voraussetzung. Ohne Handy bleiben Journal, Vorlagen-Bibliothek und Statusdaten eingeschränkt.
- Die test-signierte Uhr-App kann nur mit einer gleich signierten Handy-App sprechen. Die offizielle Glucy-Handy-App von [ctqvva/Glucy](https://github.com/ctqvva/Glucy) hat einen anderen Schlüssel. Deshalb die Glucy Handy-App (Fork) aus demselben Prerelease verwenden.
- Offline angelegte Journal-Einträge warten in einer Outbox auf den nächsten Sync. Einträge, die noch warten, kann man erst nach dem Sync bearbeiten.
- Die Statistik rechnet nur mit Daten, die auf der Uhr vorhanden sind. Exporte gibt es auf der Uhr nicht.
- Spracheingabe braucht einen Diktierdienst auf der Uhr. Wenn er fehlt, erscheint ein Hinweis; die Tastatur bleibt verfügbar.
- Watch Face Push für das Zifferblatt braucht Wear OS 6. Auf älteren Uhren bleiben das alte Zifferblatt und die Komplikationen.
- Die Wear-APK ist test-signiert. Die Glucy Handy-App (Fork) ist ebenfalls test-signiert; die Handy-App-Funktionen sind unverändert. Es gibt kein separates Handy-Release.

## Screenshots

Echte Screenshots fehlen noch. Sie werden am Gerät erstellt; hier werden keine Bilder erfunden. Die Anleitung und die Dateinamen stehen in [docs/screenshots/wear/README.md](docs/screenshots/wear/README.md).

Geplante Screenshots:

- Hauptscreen — `docs/screenshots/wear/01-hauptscreen.png` (Platzhalter)
- Menü — `docs/screenshots/wear/02-menue.png` (Platzhalter)
- Journal — `docs/screenshots/wear/03-journal.png` (Platzhalter)
- Statistik — `docs/screenshots/wear/04-statistik.png` (Platzhalter)
- Kachel — `docs/screenshots/wear/05-kachel.png` (Platzhalter)
- Zifferblatt — `docs/screenshots/wear/06-zifferblatt.png` (Platzhalter)

## Tests am Gerät

Die kurze Checkliste für Dev steht in [docs/wear-test-checklist.md](docs/wear-test-checklist.md).

## Lizenz

Dieser Fork steht unter der **GNU General Public License v3.0 (GPL-3.0)**. Siehe [LICENSE.txt](LICENSE.txt). Grundlage ist [ctqvva/Glucy](https://github.com/ctqvva/Glucy); Änderungen in diesem Fork stehen ebenfalls unter GPL-3.0.
