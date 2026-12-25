# Wear-Runde 3 (Build 93)

## Deutsch

- Hauptscreen: runder Hero-Dial mit Zielband, Grenzen-Ticks und Marker; rundes Chart-Darunter; vier Messwertzeilen.
- Zweite swipebare Kachel `QuickTileService`: 4 bis 6 feste Werte (Standard: 1/2/4 U Insulin, 20/40/60 g Kohlenhydrate), Ein-Tipp-Eintrag über `QuickAddActivity` und die bestehende Journal-Outbox. Einstellungen auf der Uhr unter Einstellungen → Schnell-Kachel.
- Datenaustausch: WatchDrip entfernt; xDrip und die übrigen Optionen bleiben.
- Diagnose-Logs aus Build 92 unverändert.

## Runde 4 (Paket 1 und 2)

- **Main Screen:** Der Wert-Dial füllt das runde Display bis zum Rand
  (224 dp, 64-sp-Wert, Minutenticks am Rand). Das Diagramm sitzt in
  einer runden Linse mit blauem Rand statt in einem Rechteck.
- **Halo-Ziffernblatt:** Das Dial-Bild ist jetzt 450 px groß und
  randnah: Ringradius 168 px, Glasdisc 128 px, größerer Wert, größere
  Status- und Alters-Pillen. Der Ambient-Ring schließt den Bogen am
  Displayrand.
- **Glucose-Kachel:** neu im Halo-Design. Runde Glasdisc mit
  Zielbogen, Rand und Ring; das Bild ist ein Quadrat mit transparenten
  Ecken und reicht bis nahe an den Displayrand.
- **Schnell-eintragen-Kachel:** neu gestaltet im Halo-Glass-Stil
  (größere Zellen, Akzent-Glühen, klare Werte). Tippen kam nicht an,
  weil `QuickAddActivity` als `exported="false"` deklariert war: die
  Kachel wird vom System-Host außerhalb der App gestartet, der Start
  wurde deshalb verworfen. Die Activity ist jetzt exportiert, und jede
  Trefferfläche hat einen eigenen Inhalt.

## English

- **Main screen:** The value dial now fills the round display to the
  bezel (224 dp, 64 sp value, minute ticks at the rim). The chart sits
  in a round lens with a blue rim instead of a rectangle.
- **Halo watch face:** The dial bitmap is now 450 px and reaches the
  edge: ring radius 168 px, glass disc 128 px, larger value, state and
  age pills. The ambient ring follows the larger arc.
- **Glucose tile:** New Halo look. Round glass disc with target arc,
  rim and ring; the picture is a square with transparent corners and
  reaches close to the display edge.
- **Quick-add tile:** New Halo glass style (larger cells, accent glow,
  clearer values). Taps did nothing because `QuickAddActivity` was
  declared `exported="false"`: the tile is started by the system tile
  host outside the app, so the launch was dropped. The activity is now
  exported, and every hit area has its own content.
