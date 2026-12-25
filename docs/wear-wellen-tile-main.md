# Wellen-Design für Kachel und Hauptbildschirm

## Deutsch

Die swipebare Glukose-Kachel auf der Uhr und der Hauptbildschirm der
Wear-App tragen jetzt dasselbe Design wie das Ziffernblatt **Glucy
Wellen**: Nachtblau mit stillem Punktraster und Wellenlinien,
Verlauf-Ring (Rosé-Rot → Mint im Ziel → Salbeigrün → helles Gold →
Amber → Rosé-Rot oben), Reiter-Marker, Status-Pille, großer Wert,
Trendpfeil, Einheit, Alters-Pille, Glas-Scheiben und Fuge-Kachel.

### Kachel (`GlucoseTileService`)

- Die Kachel rendert dasselbe runde 450-px-Design wie das Ziffernblatt,
  auf die Bildschirmgröße skaliert (`WellenTileBitmap.kt`). Ecken
  bleiben transparent, der Ring reicht bis nah an den Rand.
- **Glas-Scheiben:** links der Akku mit Füllstand und Prozent, rechts
  die Zeit im Ziel der letzten 24 Stunden. Wetter, Termine, Schritte
  und Uhrzeit bleiben auf dem Ziffernblatt; die Kachel zeigt keine
  weiteren Widgets.
- **Diagramm in der Fuge-Kachel:** Die untere Glas-Kachel trägt die
  letzten 3 Stunden als weiche Welle. Die Farbe kommt aus derselben
  Verlaufsskala wie der Ring: Rosé unten (tief), Mint im Zielbereich,
  Amber oben (hoch), Rosé-Rot ganz oben. Das Zielband liegt als
  sanftes Mint-Band dahinter, die aktuellste Messung als Punkt. Ohne
  Verlauf bleibt eine dezente Wellenlinie mit Zielband. Die
  Beschriftung oben links zeigt „Verlauf · 3 h“ (lokalisiert).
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
now use the same design as the **Glucy Wellen** watch face: night blue
with the quiet dot raster and wave lines, the spectrum ring (rose-red
→ mint in range → sage green → light gold → amber → rose-red at the
top), Reiter marker, state pill, large reading, trend arrow, unit,
age pill, glass discs and the Fuge glass tile.

### Tile (`GlucoseTileService`)

- The tile renders the same round 450 px design as the watch face,
  scaled to the screen size (`WellenTileBitmap.kt`). Corners stay
  transparent and the ring reaches close to the rim.
- **Glass discs:** battery with fill level and percentage on the left,
  24 h time in range on the right. Weather, calendar events, steps and
  the clock stay on the watch face; the tile shows no other widgets.
- **Chart in the Fuge tile:** the bottom glass tile carries the last
  3 hours as a smooth wave. Its colour comes from the same spectrum
  scale as the ring: rose at the bottom (low), mint in target, amber
  at the top (high), rose-red at the very top. The target range sits
  behind it as a soft mint band, and the newest reading is a dot.
  Without history a quiet wave line and the target band remain. The
  label at the top left reads “History · 3 h” (localized).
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
