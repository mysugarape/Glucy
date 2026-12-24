# Screenshots der Uhr

Hier fehlen noch echte Screenshots. Es gibt bewusst keine erfundenen oder bearbeiteten Bilder. Dev erstellt sie auf der Uhr und legt sie mit den unten genannten Dateinamen in diesem Ordner ab. Danach die Platzhalter in der README durch echte Bilder ersetzen.

## Benötigte Screenshots

| Datei | Inhalt |
| --- | --- |
| `01-hauptscreen.png` | Hauptscreen mit Glukosewert, Verlauf und Karten |
| `02-menue.png` | Menü mit Kacheln (u. a. Status, Statistik, Journal) |
| `03-journal.png` | Journal-Liste mit Einträgen und Notiz-Schaltflächen |
| `04-statistik.png` | Statistik mit TIR, Durchschnitt und GMI |
| `05-kachel.png` | Kachel auf dem Zifferblatt-Karussell |
| `06-zifferblatt.png` | Zifferblatt **Glucy-Zifferblatt** im Normalmodus |

## Anleitung für Dev

1. Auf der Uhr **Entwickleroptionen** und **ADB-Debugging** (oder WLAN-Debugging) einschalten.
2. Uhr mit dem Rechner verbinden, zum Beispiel per `adb connect <Uhr-IP>:<Port>` oder USB.
3. Verbindung prüfen:

   ```sh
   adb devices
   ```

4. Den gewünschten Screen auf der Uhr öffnen.
5. Screenshot vom Gerät holen:

   ```sh
   adb exec-out screencap -p > docs/screenshots/wear/01-hauptscreen.png
   ```

   Für die weiteren Bilder den Dateinamen aus der Tabelle nehmen.
6. Für die Kachel diese im Kachel-Karussell der Uhr anzeigen und dort den Screenshot machen.
7. Für das Zifferblatt **Glucy-Zifferblatt** auswählen, kurz warten und im Normalmodus fotografieren bzw. per `screencap` aufnehmen.
8. Danach Wireless- und ADB-Debugging auf der Uhr wieder ausschalten.
9. In der Haupt-README die Platzhalterliste durch Markdown-Bilder ersetzen, zum Beispiel:

   ```markdown
   ![Hauptscreen](docs/screenshots/wear/01-hauptscreen.png)
   ```
