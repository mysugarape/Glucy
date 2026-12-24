# Glucy Watch-Build (Fork)

Dieser Fork von [ctqvva/Glucy](https://github.com/ctqvva/Glucy) erweitert die **Wear-OS-Uhr**. Die Handy-App-Oberfläche bleibt unverändert. Veröffentlicht wird hier nur eine test-signierte Watch-APK.

## Voraussetzung

- Die **Glucy-Handy-App** von [ctqvva/Glucy](https://github.com/ctqvva/Glucy) ist Pflicht. Sie auf dem Handy installieren und mit der Uhr koppeln.
- Die Uhr-App nutzt die Daten der Handy-App: Journal, Vorlagen, Mahlzeiten-Bibliothek, Alarm-Schwellen und Sensorstatus.
- Den Sensor-Modus (Handy hält den Sensor oder Uhr/Standalone) schaltet man weiterhin nur in der Handy-App um.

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

Die APK ist test-signiert und kein Store-Release. Spätere Builds mit derselben Signatur aktualisieren die Installation.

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
- **Sensor:** Der Standalone-Modus der Handy-App wird gespiegelt. Die Uhr zeigt, wer den Sensor hält.
- **Status:** Verbindung zum Handy, letzter Sync, Sensorstatus, Akku von Uhr und Sensor.
- **Statistik:** TIR (70–180), Durchschnitt und GMI für 24 Stunden, 7 Tage und 14 Tage.
- **Kachel:** drei Varianten – Wert mit Verlauf, großer Wert, Wert mit IOB/COB. Umschalten in den Uhr-Einstellungen.
- **Alarme:** Schwellen nur anzeigen; Bearbeiten bleibt in der Handy-App. Dazu Sensor-Ablauf und Wechselstelle.
- **Notizen:** Tastatur und Spracheingabe auf der Uhr.
- **Zifferblatt:** Glukose, Verlauf, IOB/COB und anpassbare Komplikationen.

Keine Bolus-Rechner und keine Dosierhinweise.

## Bekannte Grenzen

- Die Handy-App ist Voraussetzung. Ohne Handy bleiben Journal, Vorlagen-Bibliothek und Statusdaten eingeschränkt.
- Offline angelegte Journal-Einträge warten in einer Outbox auf den nächsten Sync. Einträge, die noch warten, kann man erst nach dem Sync bearbeiten.
- Die Statistik rechnet nur mit Daten, die auf der Uhr vorhanden sind. Exporte gibt es auf der Uhr nicht.
- Spracheingabe braucht einen Diktierdienst auf der Uhr. Wenn er fehlt, erscheint ein Hinweis; die Tastatur bleibt verfügbar.
- Watch Face Push für das Zifferblatt braucht Wear OS 6. Auf älteren Uhren bleiben das alte Zifferblatt und die Komplikationen.
- Die Watch-APK ist test-signiert. Die Handy-APK wird hier nicht veröffentlicht und nicht verändert.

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
