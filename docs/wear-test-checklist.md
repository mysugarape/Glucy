# Test-Checkliste Uhr (Etappe 7/8)

Kurz am Gerät prüfen. Wear-APK und **Glucy Handy-App (Fork)** aus demselben Prerelease sind installiert (gleicher Testschlüssel, gleicher Paketname). In der Handy-App ist **Einstellungen → Uhren → Wear OS** eingeschaltet.

## Werte über die Handy-App (Standard)

- [ ] Sensor mit der Handy-App verbinden; dort kommen Werte an.
- [ ] Uhr-App öffnen: Die Werte der Handy-App erscheinen auf der Uhr, ohne den Sensor mit der Uhr zu koppeln.
- [ ] Sensor-Screen der Uhr zeigt den Handy-Modus und „Handy hält den Sensor“ (nicht Standalone).
- [ ] Status-Screen zeigt **Handy: Verbunden** und einen aktuellen letzten Sync.

## „Uhr einrichten“ und Erkennung

- [ ] In der Handy-App **Einstellungen → Uhren → Wear OS** öffnen: Die Uhr erscheint und zeigt **Verbunden** (nicht „Keine Uhr verbunden“).
- [ ] **Uhr einrichten** öffnen: Die installierte Uhr-App wird erkannt, Version 1.3.4-Alpha; der Status zeigt **Uhr-App entspricht der Smartphone-App**.
- [ ] **Uhr-App prüfen** antippen: Der Status wird frisch abgefragt.
- [ ] Falls eine passende Version angeboten wird: **Passende Version installieren** lädt die Wear-APK aus dem Fork-Release und startet die Installation per WLAN-ADB. Die Signaturprüfung muss durchlaufen (kein Signaturfehler).
- [ ] Im Handy-Modus kommen Werte auf der Uhr an; der letzte Sync im Status ist aktuell.

## Automatischer Sensorwechsel

- [ ] In der Handy-App **Einstellungen → Uhren → Wear OS → Erweitert**: **Sensor automatisch wechseln** einschalten (Standard: aus).
- [ ] Handy in Reichweite: Uhr bleibt im Handy-Modus („Handy hält den Sensor“).
- [ ] Handy außer Reichweite bringen (z. B. ein Zimmer weiter, Handy bleibt liegen) oder Bluetooth am Handy ausschalten: Die Uhr übernimmt den Sensor nach kurzer Zeit selbst (**Standalone**, „Uhr hält den Sensor“) und bekommt direkt Werte, sofern der Sensor unterstützt wird (Managed-Sensor wie Libre 3/Sibionics/AiDex/Medtrum/Ottai oder Dexcom G7/ONE+).
- [ ] Handy wieder in Reichweite: Das Handy übernimmt wieder; die Uhr zeigt wieder den Handy-Modus („Handy hält den Sensor“).
- [ ] Schalter aus: Kein automatischer Wechsel; die Uhr bleibt ohne eigenen Sensor.
- [ ] Sensor-Typ beim Test notieren.

## Wischen

- [ ] Hauptscreen: vertikal durch die Karten wischen, unten kommt man wieder nach oben.
- [ ] Zurück-Geste schließt Unteransichten und führt zum richtigen Screen zurück.
- [ ] Menü öffnen, Status, Statistik und Journal öffnen und wieder zurückgehen.

## Krone

- [ ] In Menü, Journal, Statistik und Einstellungen mit der Krone scrollen.
- [ ] Journal: Menge bzw. Zeit mit der Krone oder den +/- Tasten ändern.
- [ ] Kein Hängenbleiben, kein Sprung auf einen anderen Screen.

## Standalone

- [ ] In der Handy-App den Sensor-Modus auf die Uhr (Standalone) umschalten.
- [ ] Uhr-Sensor-Screen zeigt „Uhr hält den Sensor“ und den Standalone-Hinweis.
- [ ] Status-Screen zeigt denselben Halter. Schalter in der Handy-App lassen; auf der Uhr ist kein Schalter.
- [ ] Zurück auf Handy-Modus schalten: Uhr zeigt wieder „Handy hält den Sensor“.

## Zifferblatt-Einstellungen

- [ ] Zifferblatt **Glucy-Zifferblatt** auswählen.
- [ ] Akzentfarbe, Ziffernverlauf, Hintergrund und Always-on-Stil umschalten.
- [ ] Sekunden, Wetter und Punktraster ein-/ausschalten.
- [ ] Akku, Schritte, IOB und COB als Komplikation wählen; Glukose, Verlauf und Datum bleiben fest.
- [ ] Always-on-Anzeige kurz prüfen (Zeit und Glukose sichtbar, gedimmt).

## Spracheingabe

- [ ] Journal → Notiz: Spracheingabe starten, Berechtigung erteilen, Text diktieren.
- [ ] Text erscheint im Notizfeld und lässt sich mit der Tastatur ändern.
- [ ] Ohne Diktierdienst erscheint der Hinweis „Spracheingabe nicht verfügbar“; Tastatur funktioniert weiter.

## Outbox ohne Handy

- [ ] Handy ausschalten oder Bluetooth am Handy trennen.
- [ ] Journal-Eintrag mit Notiz anlegen: Eintrag erscheint als wartend.
- [ ] Uhr-App schließen und neu öffnen: Eintrag ist weiterhin da (Outbox).
- [ ] Löschen eines wartenden oder bestätigten Eintrags prüfen; kein doppelter Eintrag nach Verbindung.
- [ ] Handy wieder verbinden: Sync bestätigt den Eintrag, wartend-Markierung verschwindet.
- [ ] Eintrag bearbeiten (Menge, Zeit, Notiz) und löschen; Änderungen kommen auf dem Handy an.
- [ ] Wartenden Eintrag öffnen: Hinweis „Erst nach Sync bearbeitbar“ erscheint.

## Zusätzlich kurz

- [ ] Status: Verbindung, letzter Sync, Sensorstatus sowie Akku von Uhr und Sensor.
- [ ] Statistik: 24 h, 7 Tage und 14 Tage umschalten; TIR, Durchschnitt und GMI plausibel.
- [ ] Kachel: drei Varianten in den Uhr-Einstellungen durchschalten.
- [ ] Alarme: Schwellen nur lesen; Sensor-Ablauf und Wechselstelle anklicken.
