# Wellen-Design für Kachel und Hauptbildschirm

## Deutsch

Die swipebare Glukose-Kachel auf der Uhr und der Hauptbildschirm der
Wear-App tragen das Design des Ziffernblatts **Glucy Wellen**: Nachtblau
mit stillem Punktraster und Wellenlinien, Verlauf-Ring (Rosé-Rot → Mint
im Ziel → Salbeigrün → helles Gold → Amber → Rosé-Rot oben),
Reiter-Marker, Status-Pille, großer Wert, Trendpfeil, Einheit,
Alters-Pille, Zielbereich und Fuge-Kachel. Die Kachel selbst ist auf die
Werte reduziert und wiederholt keine Ziffernblatt-Widgets.

### Kachel (`GlucoseTileService`)

- Die Kachel rendert das runde 450-px-Design auf die Bildschirmgröße
  skaliert (`WellenTileBitmap.kt`). Ecken bleiben transparent, der Ring
  reicht bis nah an den Rand.
- **Nur Werte:** Die Kachel zeigt Wert, Trendpfeil, Einheit, Alters-Pille,
  Status-Pille, Zielbereich-Grenzen am Ring und das Verlaufs-Diagramm.
  Akku, Zeit im Ziel, Wetter, Termine, Schritte und Uhrzeit sind bewusst
  nicht auf der Kachel; sie bleiben auf dem Ziffernblatt. Wert, Trendpfeil,
  Einheit und Alters-Pille sind dafür größer als auf dem Ziffernblatt.
- **Zielbereich:** Die Grenzwerte stehen groß am Ring und zusätzlich als
  Spanne (z. B. „3,9–10,0“) rechts in der Diagramm-Kopfzeile.
- **Diagramm in der Fuge-Kachel (neu):** Die untere Glas-Kachel ist ein
  ruhiges Panel nur für den Verlauf der letzten 3 Stunden. Eine dezente
  Stunden-Hairline und Fuß-Ticks gliedern die Zeit. Das Zielband liegt
  als Mint-Fläche mit gestrichelten Grenzlinien dahinter. Die Messwerte
  laufen als glatte, monotone Welle (kein Überschwingen zwischen den
  Punkten) in der Verlaufsskala des Rings: Rosé unten (tief), Mint im
  Zielbereich, Amber oben (hoch), Rosé-Rot ganz oben. Darunter liegt eine
  weiche Flächenfüllung in der Ringfarbe des aktuellen Werts, die neueste
  Messung trägt einen leuchtenden Punkt mit Ring und hellem Kern. Ohne
  Verlauf bleibt eine dezente Wellenlinie mit Zielband. Die Kopfzeile
  zeigt links „Verlauf · 3 h“ (lokalisiert).
- Die frühere Kachel-Stil-Umschaltung (Verlauf / großer Wert /
  IOB-COB) ist entfernt; die Kachel zeigt jetzt immer das
  Wellen-Design mit Diagramm. IOB und COB stehen weiter auf dem
  Ziffernblatt und als Pillen auf dem Hauptbildschirm.

### Hauptbildschirm (`MainScreen`)

- **Großer Werte-Ring als Hauptelement:** Der Held ist ein 224-dp-Ring
  mit derselben Geometrie und denselben Farben wie das Ziffernblatt
  (236° von 152° bis 388°, Mittelpunkt (225, 212), Radius 180 im
  450er-Raum), inklusive Punktraster, Wellenlinien, Reiter-Marker,
  Status-Pille, Wert, Trendpfeil, Einheit, Alters-Pille und
  Grenzwert-Beschriftung. Delta-Pille und zweite Spur bleiben, wenn
  die App sie liefert.
- **Diagramm:** Die interaktive Diagramm-Karte ist jetzt eine
  Fuge-Glas-Karte (abgerundete 22 dp, Glasverlauf, Lichtkante, Fuge)
  und zeichnet Spur, Zielband, Raster und Beschriftungen in der
  Wellen-Palette: Rosé tief, Mint im Ziel, Amber hoch, Rosé sehr
  hoch; Zielband in Mint. Zoomen, Verschieben, Bereichs-Chip,
  Scrubbing, Tippen zum Kalibrieren, Zurück-auf-Jetzt bleiben
  unverändert. Die Wellen-Palette schaltet der Parameter `wellen` in
  `InteractiveWearChartPanel` (`ChartScreen.kt`); die Zeichenroutine
  `WearChart` liegt in `WearChart.kt`.
- **Hintergrund:** Nachtblauer Verlauf mit blauem Halo, Punktraster
  und zwei weichen Wellenlinien wie auf dem Ziffernblatt.
- Alle bisherigen Funktionen bleiben: Tippen auf den Wert kalibriert,
  Messwert-Liste mit „+“ für das Journal, Verlauf, Menü, IOB/COB/eIOB-
  Pillen, Peer-Chips und Sensor-Kapsel. Keine neuen Widgets.

### Warum das Diagramm passt

Das Diagramm macht das Design nicht voll: Auf der Kachel nimmt es den
Platz ein, den auf dem Ziffernblatt Uhrzeit, Termin und Schritte
haben (die dort bleiben). Auf dem Hauptbildschirm ersetzt es nur die
Farben der bestehenden Diagramm-Karte. Der Ring bleibt in beiden
Fällen das größte Element; die Welle im Glas ist ruhig und nutzt
dieselbe Farbskala wie der Ring.

### Gemeinsame Quelle

`WellenDesign.kt` (Paket `tk.glucodata.glucosecomplication`) hält
Geometrie, Farben, Ringstopps und die Skalenfunktionen für
Ziffernblatt, Kachel und Hauptbildschirm. Das Ziffernblatt selbst
sieht unverändert aus; seine Version bleibt 23 / 1.20.

Die Design-Vorschau ist `wellen-tile-main.html` auf der
Vorschau-Seite. Sie ist eine gerenderte Vorschau, kein Gerätefoto.

---

# Wellen design for the tile and the main screen

## English

The swipeable glucose tile on the watch and the Wear app's main screen
use the design of the **Glucy Wellen** watch face: night blue with the
quiet dot raster and wave lines, the spectrum ring (rose-red → mint in
range → sage green → light gold → amber → rose-red at the top), Reiter
marker, state pill, large reading, trend arrow, unit, age pill, target
range and the Fuge glass tile. The tile itself is reduced to the values
and repeats no watch-face widgets.

### Tile (`GlucoseTileService`)

- The tile renders the round 450 px design, scaled to the screen size
  (`WellenTileBitmap.kt`). Corners stay transparent and the ring reaches
  close to the rim.
- **Values only:** The tile shows the reading, trend arrow, unit, age
  pill, state pill, target-range limits at the ring and the history
  chart. Battery, time in range, weather, calendar events, steps and the
  clock are left off the tile on purpose; they stay on the watch face.
  Reading, trend arrow, unit and age pill are larger than on the face.
- **Target range:** The limits sit large beside the ring and also as a
  range (for example “3,9–10,0”) on the right of the chart header.
- **Chart in the Fuge tile (new):** The bottom glass tile is a calm
  panel for the last 3 hours only. A quiet hour hairline and foot ticks
  divide the time. The target range sits behind it as a mint area with
  dashed limit lines. The readings run as a smooth monotone wave (no
  overshoot between points) in the ring's value scale: rose at the
  bottom (low), mint in target, amber at the top (high), rose-red at the
  very top. A soft area fill below the wave uses the current reading's
  ring colour, and the newest reading carries a glowing dot with ring
  and bright core. Without history a quiet wave line and the target
  range remain. The header at the top left reads “History · 3 h”
  (localized).
- The old tile style switch (trace / large value / IOB-COB) is
  removed; the tile now always shows the Wellen design with the
  chart. IOB and COB stay on the watch face and as pills on the main
  screen.

### Main screen (`MainScreen`)

- **Large value ring as the main element:** the hero is a 224 dp ring
  with the same geometry and colours as the watch face (236° from
  152° to 388°, centre (225, 212), radius 180 in 450 space), including
  the dot raster, wave lines, Reiter marker, state pill, reading,
  trend arrow, unit, age pill and limit labels. Delta pill and second
  lane stay when the app supplies them.
- **Chart:** the interactive chart card is now a Fuge glass card
  (22 dp corners, glass gradient, light edge, seam) and draws trace,
  target band, grid and labels in the Wellen palette: rose for low,
  mint in range, amber for high, rose for very high; target band in
  mint. Zoom, pan, range chip, scrubbing, tap to calibrate and
  back-to-now are unchanged. The `wellen` flag of
  `InteractiveWearChartPanel` (`ChartScreen.kt`) selects the Wellen
  palette; the drawing routine `WearChart` lives in `WearChart.kt`.
- **Backdrop:** night-blue gradient with blue halo, dot raster and two
  soft wave lines like the watch face.
- All earlier functions remain: tapping the value calibrates, the
  reading list with “+” for the journal, history, menu, IOB/COB/eIOB
  pills, peer chips and sensor capsule. No new widgets.

### Why the chart fits

The chart does not crowd the design: on the tile it takes the place
that the clock, next event and steps fill on the watch face (which
keep them). On the main screen it only recolours the existing chart
card. The ring stays the largest element in both places; the wave in
the glass is quiet and uses the same colour scale as the ring.

### One shared source

`WellenDesign.kt` (package `tk.glucodata.glucosecomplication`) holds
geometry, colours, ring stops and scale helpers for the watch face,
the tile and the main screen. The watch face itself looks unchanged;
its version stays 23 / 1.20.

The design preview is `wellen-tile-main.html` on the proposal site.
It is a rendered preview, not a device photo.
