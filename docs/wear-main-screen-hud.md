# Wear main screen: "Cockpit HUD" design brief

> Updated: the main screen now uses the Wellen Amber design of the watch face
> (ring, Reiter marker, graph paper, glass and Fuge tile, chart in the Wellen
> palette). See [wear-wellen-tile-main.md](wear-wellen-tile-main.md) for the
> current tile and main-screen design in German and English.

Goal: the watch app must not read like the stock Glucy Wear layout. It must
feel like an instrument, not a list with a card. Every element answers "how am
I now?" first and everything else second.

## Look

- Ground: deep blue-black vertical gradient (`#101B2D -> #0B1017 -> #05080E`)
  with a faint dot raster and one soft radial glow behind the hero, tinted by
  the current glucose state colour. No flat grey panels.
- Glass layers: rounded cards (26-28 dp) with a vertical gradient surface, a
  1 dp light border on the top edge and a dark body. Cards float on the
  gradient ground; nothing is a plain filled rectangle.
- Data colour is sacred: the state colour (in range / high / low, from the
  phone palette) tints the value, glow, rail marker and badge. Chrome stays
  blue (`#8FC7FF`). Never use the accent for data.
- Numbers: IBM Plex Sans Condensed, bold, tight tracking. Labels: small
  uppercase, letter spacing 1.1-1.6 sp, muted blue-grey.

## Main screen, top to bottom

1. **Hero dial (edge-to-edge)**
   - Round dial fills the display to the bezel: 224 dp body, 222 dp canvas,
     ring radius 86% of the half-width, 7 dp stroke. Minute ticks around
     the rim give instrument feel and use the dead space at the edge.
   - State badge (dot + "In range" / "High" / "Low") left, reading age right.
   - Value huge (64 sp) with the trend arrow directly beside it, tap =
     calibrate (unchanged behaviour).
   - Delta pill and, when the sensor shows two lanes, the second lane.
   - **Range rail**: circular target gauge. Target band segment in
     green, tick marks at the target limits, a glowing marker on the current
     value. Target limits printed under the rail. This is the signature
     element of the screen.
2. **Chart lens**: the existing interactive chart (pan, zoom, range chip,
   scrub, tap to calibrate) in a round lens — 38 dp top radius, 56 dp
   bottom radius — so it reads as part of the round dial, not a pasted
   rectangle. Soft blue rim light, dark inner shading.
3. **Metric pills**: IOB, COB, eIOB and peer sensors as glass pills with a
   small colour dot, uppercase label and condensed value.
4. **Sensor capsule**: a circular life ring (percent inside) plus sensor name
   and "Day X · connected". Replaces the old progress bar.
5. Below the first viewport: section label "Readings", the reading rows (tap
   to calibrate, "+" to add journal), History entry, and a gradient Menu
   button.

## Rules

- No function is removed: tap value, tap rows, "+", chart gestures, range
  chip, peer tap, history, menu, empty/no-sensor/stale states all stay.
- No hard-coded German UI text; use existing string resources.
- Small screens first: nothing may draw outside the round bezel; the hero
  dial may touch the bezel; hero/chart column uses 2 dp side padding;
  content below the first viewport keeps 15 dp side padding.

---

## Deutsche Fassung (Kurzform)

Der Hauptbildschirm füllt das runde Display bis zum Rand: großer
Wert-Dial (224 dp) mit Zielband, Grenzen und Markierung, darunter eine
runde Diagramm-Linse statt eines Rechtecks. Keine leere Fläche, oben nur
die Uhrzeit. Alle Funktionen bleiben unverändert.
