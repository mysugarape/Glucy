# Wellen-Ziffernblatt (Reiter) — Umsetzung und Entscheidungen

## Deutsch

Wellen Amber mit dem Reiter-Marker ist jetzt das gebündelte
WFF-v4-Ziffernblatt der Wear-App (`watchface/`, Paket
`tk.glucodata.ng.watchfacepush.glucose`, Version 23 / 1.20, Anzeigename
**Glucy Wellen**). Die Lieferung bleibt Watch Face Push über
`assets/default_watchface.apk`; das Ziffernblatt wird nicht per
Sideload installiert.

### Gestaltung und Werte

- **Wellen-Amber-Basis:** `BundledFaceValueDataSourceService` rendert
  ein opakes 450-px-Bild in Android Canvas: Nachtblau-Hintergrund mit
  stillem Punkt-Raster (20 Ringe, ungerade Ringe um einen halben
  Schritt versetzt), Ring mit Verlauf Rosé-Rot → Mint im Ziel →
  Salbeigrün → helles Gold → Amber → Rosé-Rot ganz oben, offene Lücke
  unten in der Mitte, Skalenstriche und Grenzwert-Beschriftung (3,9 /
  10,0 in mmol/L bzw. die echten Zielgrenzen der App). Der Verlauf ist
  ein `SweepGradient` im Canvas, um 152° gedreht, mit weichem Schein
  und dunklem Kanal; die Farbstopps liegen in k-Einheiten relativ zu
  den Zielgrenzen. Der Ring umfasst 236° von 152° bis 388° um
  Mittelpunkt (225, 212) mit Radius 180.
- **Reiter-Marker:** Eine leuchtende Kapsel sitzt auf dem Ring an der
  Stelle des aktuellen Werts, wie ein Schieberegler-Knopf: Amber-Rand,
  heller Kern, weicher Schein, Breite 31 / 24 / 12,5 px, als kurzer
  Bogen von ±3,8° um die Wertposition. Die Farbe nimmt er an der Stelle
  des Werts auf dem Ring an: tief Rosé-Rot, im Ziel Mint, hoch Amber,
  ganz oben wieder Rosé-Rot. Bei fehlendem Wert verschwindet der Marker.
- **Zustand, Wert, Trend und Alter:** Status-Pille (lokalisiert: Im
  Ziel / Hoch / Tief), großer Wert, Trendpfeil der App, Einheit
  (MMOL/L bzw. MG/DL) und Alters-Pille („vor N Min.“, lokalisiert)
  stehen im Zentrum in der Palette der Wertstelle. Fehlt ein Wert,
  erscheinen ein Strich und „Kein Wert“ statt eines alten Werts.
- **Zeit im Ziel:** Unten links zeigt das Blatt „IM ZIELBEREICH 82 %“
  aus den echten Werten der letzten 24 Stunden
  (`NotificationHistorySource.getDisplayHistory`, 5-Minuten-Cache);
  ohne Werte steht dort „—“.
- **Glas-Scheiben:** Akku links und Wetter rechts sitzen in zwei
  Glas-Scheiben mit Fuge, haarfeinem Ring und Icon. Der Füllstand des
  Akku-Icons folgt dem System-Akkustand; die Prozentzahl kommt aus
  `WATCH_BATTERY`. Das Wetter zeigt die Temperatur (`4°`) und blendet
  sich aus, wenn WFF Wetter als nicht verfügbar meldet oder
  `showWeather` aus ist.
- **Fuge auf Glas:** Die abgerundete Glas-Kachel unten trägt die Fuge
  (durchgehende Linie) und den Trenner zwischen linker Uhr-Spalte und
  rechter Spalte mit nächstem Termin („TERMIN“) und Schritten
  („SCHRITTE“); Beschriftungen lokalisiert.
- **Obere Zeile:** Feste farbige Labels `IOB` (blau), `·` und `COB`
  (amber) mit den Werten aus `JournalIobDataSourceService` und
  `JournalCobDataSourceService`.
- **Datum:** Systemquelle `DAY_AND_DATE`, zentriert unter der Uhrzeit.
- **Kalender:** Nächster Termin über die Wear-OS-Systemquelle
  `NEXT_EVENT` in der rechten Spalte der Kachel. Ohne Termin bleibt das
  Feld leer. Die Quelle braucht die Komplikations-Berechtigung des
  Systems auf der Uhr; bis zur Freigabe bleibt das Feld leer. Die App
  liest keine Telefon-Kalender.
- **Nicht übernommen:** Ein Delta wie „Δ +0,3“ stand in der Vorlage,
  ist aber in den Komplikationsdaten nicht zuverlässig verfügbar (nur
  Trendrate und Alter). Statt eines erfundenen Deltas zeigt Wellen
  Alter und Trendpfeil.

### Technischer Aufbau

Das Dial-Bitmap (Slot 5, `PHOTO_IMAGE`, 450 × 450) enthält Hintergrund,
Raster, Ring, Reiter, Wert, Pfeil, Einheit, Pillen, Glas-Scheiben samt
Icons, Fuge und Kachel samt lokalisierten Labels und Zeit-im-Ziel-Zeile.
Darüber liegen als native WFF-Elemente: Uhrzeit (DigitalClock, IBM Plex
Sans Light 42), Datum (Slot 6), Wetter-Temperatur, IOB/COB-Zeile mit
Slots 7/8, Termin (Slot 9), Schritte (Slot 4) und Akku-Prozent (Slot 3).
Der Farbverlauf entsteht nur in Android Canvas (`SweepGradient`); es gibt
keine Animationen und keine Timer im Ziffernblatt. Das Bitmap wird nur
neu gezeichnet, wenn sich die Komplikationsdaten ändern. Der
Bounding-Bereich von Slot 5 umfasst die ganze Fläche (0, 0, 450 × 450):
WFF schneidet Slot-Inhalte an der Bounding Area ab („Any content outside
of the bounding area is cropped“). In Build 125 war die Touch-Fläche
130, 88, 270 × 232; die Uhr schnitt das Dial-Bild dadurch auf ein
Rechteck in der Mitte ab, sodass der größte Teil des Rings, die
Glas-Scheiben, die Kachel, der Reiter-Marker und die Zeit-im-Ziel-Zeile
fehlten. Die übrigen Slots behalten ihre engen Bounding-Boxen, damit
sich ihre Tipp-Flächen nicht überlappen; die des Dials liegt bewusst
über der ganzen Fläche.

### Ambient und Bedienung

Immer-An-Zeit ist eine Systemoption. Ist sie eingeschaltet, zeigt Wellen
einen rein schwarzen Hintergrund, das Dial-Bitmap mit Alpha 150, die
Uhrzeit mit reduziertem Alpha (225) und Datum, Wetter, IOB/COB-Zeile,
Termin, Schritte und Akku lesbar mit verringerter Deckkraft. Die
IOB/COB-Gruppe liegt bei Alpha 200.

Alle Ambient-Wechsel haben `duration="0.0"`, damit beim Wechsel keine
Übergangsanimation flackert oder zusätzliche Bilder braucht. Das Blatt
hat keine Animationen, keine Sekunden und keine eigenen Weck-Timer; die
Uhrzeit aktualisiert Wear OS im Ambient einmal pro Minute. Die
Komplikationen nutzen die System- bzw. Push-Aktualisierung (Glukose bei
neuen Werten, IOB/COB höchstens alle 300 Sekunden). Ist Always-on im
System aus, werden die Ambient-Elemente nie sichtbar und der aktive
Aufbau bleibt unverändert. Bearbeitbar sind IOB, COB, Batterie und
Schritte; Dial, Datum, Wetter und Kalender bleiben fest. Ein Tipp auf
den Dial öffnet JugglucoNG.

### Prüfung: Meridian, Porcelain, Aurora im selben APK

**Ergebnis:** Als drei zusätzliche, gleichzeitig im Ziffernblatt-Picker
auswählbare Ziffernblätter im selben APK geht es nicht. Wear OS 6 gibt
jeder App über Watch Face Push genau **einen** Slot (eigene Prüfung
gegen die Android-Entwicklerdoku und Berichte anderer Wear-Apps).
Ein APK kann zwar mehrere WFF-Pakete in `assets` bündeln, aber nur
eines davon im Slot halten.

Mögliche Wege und Aufwand:

1. **WFF-Flavors in einem Paket:** Meridian, Porcelain und Aurora als
   Stile im selben Ziffernblatt (Umschalter in der
   Ziffernblatt-Bearbeitung, ein Eintrag im Picker). Aufwand grob
   3–5 Tage: drei Layouts in WFF, eigene App-Bitmaps für die
   dynamischen Teile, Flavors/Tests. Kein zweiter Picker-Eintrag.
2. **Slot-Wechsel per Telefon:** Mehrere WFF-Pakete und Tokens bauen,
   auf dem Telefon auswählen und den einen Slot per Watch Face Push
   austauschen. Aufwand grob 3–5 Tage zusätzlich, aber immer nur ein
   Ziffernblatt sichtbar, Wechsel setzt die Bearbeitung des
   Ziffernblatts zurück; nicht „gleichzeitig auswählbar“.
3. **Eigenes Zusatz-APK** als zweite App mit eigenem Push-Slot: eigener
   Store-/Build-Aufwand, weiterhin nur ein Slot je App.
4. **Sideload** der drei Pakete: auf der Xiaomi Watch 5 verworfen, weil
   es den Picker nach der Auswahl sperrt.

Wellen bleibt die eine gebündelte Variante; Meridian, Porcelain und
Aurora wurden nur geprüft, nicht gebaut.

---

# Wellen watch face (Reiter) — implementation and decisions

## English

Wellen Amber with the Reiter marker is now the bundled WFF v4 watch face
of the Wear app (`watchface/`, package
`tk.glucodata.ng.watchfacepush.glucose`, version 23 / 1.20, display name
**Glucy Wellen**). Delivery stays on Watch Face Push through
`assets/default_watchface.apk`; the face is not sideloaded.

### Design and values

- **Wellen Amber base:** `BundledFaceValueDataSourceService` renders an
  opaque 450 px bitmap in Android Canvas: night-blue field with the
  quiet dot raster (twenty rings, odd rings offset by half a step), a
  ring with the gradient rose-red → mint in range → sage green → light
  gold → amber → rose-red at the very top, the open gap at bottom
  centre, tick marks and limit labels (3.9 / 10.0 in mmol/L or the app's
  real target limits). The gradient is a `SweepGradient` in the canvas,
  rotated to 152°, with a soft glow and a dark channel; its colour stops
  live in k units relative to the target limits. The ring spans 236°
  from 152° to 388° around centre (225, 212) with radius 180.
- **Reiter marker:** A glowing capsule sits on the ring at the current
  value, like a slider knob: amber rim, bright core, soft glow, widths
  31 / 24 / 12.5 px, drawn as a short arc of ±3.8° around the value
  position. It takes the colour of the value's place on the ring:
  rose-red when low, mint in range, amber when high, rose-red again at
  the very top. With no reading the marker disappears.
- **State, value, trend and age:** state pill (localized: In range /
  High / Low), large reading, the app's trend arrow, unit (MMOL/L or
  MG/DL) and age pill (`N min ago`, localized) sit in the centre in the
  palette of the value position. A missing reading shows a dash and the
  localized “No value” state instead of a stale number.
- **Time in range:** bottom left reads `IN RANGE 82 %` from the real
  readings of the last 24 hours
  (`NotificationHistorySource.getDisplayHistory`, 5-minute cache);
  without readings it shows `—`.
- **Glass discs:** battery on the left and weather on the right sit in
  two glass discs with a seam, hairline ring and icon. The battery icon
  fill follows the system battery level; the percentage comes from
  `WATCH_BATTERY`. Weather shows the temperature (`4°`) and hides when
  WFF reports weather unavailable or `showWeather` is off.
- **Fuge on glass:** the rounded glass tile at the bottom carries the
  seam (continuous line) and the divider between the left clock column
  and the right column with next event (`Event`) and steps (`Steps`),
  labels localized.
- **Top line:** fixed coloured labels `IOB` (blue), `·` and `COB`
  (amber) with the values from `JournalIobDataSourceService` and
  `JournalCobDataSourceService`.
- **Date:** system `DAY_AND_DATE` source, centered under the time.
- **Calendar:** next event through the Wear OS system source
  `NEXT_EVENT` in the right column of the tile. It stays blank when
  there is no event. The source needs the watch's complication-data
  permission; until it is granted the field stays empty. The app does
  not read phone calendars directly.
- **Left out:** the template's delta (“Δ +0,3”) is not reliably
  available in the complication data (only trend rate and age). Wellen
  shows the age and trend arrow instead of inventing a delta.

### Technical layout

The dial bitmap (slot 5, `PHOTO_IMAGE`, 450 × 450) contains the field,
raster, ring, Reiter marker, value, arrow, unit, pills, glass discs with
icons, Fuge and tile with localized labels and the time-in-range line.
Native WFF elements sit on top: clock (DigitalClock, IBM Plex Sans Light
42), date (slot 6), weather temperature, IOB/COB line with slots 7/8,
calendar event (slot 9), steps (slot 4) and battery percentage (slot 3).
The gradient is drawn only in Android Canvas (`SweepGradient`); the face
has no animations and no timers. The bitmap redraws only when the
complication data changes. Slot 5 keeps its bounding area across the
whole face (0, 0, 450 × 450): WFF crops slot content to the bounding
area ("Any content outside of the bounding area is cropped"). Build 125
used a smaller tap box (130, 88, 270 × 232), so the watch cut the dial
image to a centre rectangle and the rest of the ring, the glass discs,
the tile, the Reiter marker and the in-range line were missing. The
other slots keep their small bounding boxes so their tap areas do not
overlap; the dial's tap area intentionally covers the whole face.

### Ambient and interaction

Always-on is a system option. When it is on, Wellen shows a pure black
background, the dial bitmap at alpha 150, the clock at reduced alpha
(225), and date, weather, IOB/COB line, event, steps and battery
readable at reduced alpha. The IOB/COB group uses alpha 200.

All ambient changes use `duration="0.0"` so no transition animation
flickers or needs extra frames. The face has no animations, seconds or
face-owned wake timers; Wear OS refreshes the ambient clock once per
minute. Complications use system or push updates (glucose on new
readings, IOB/COB at most every 300 seconds). When system Always-on is
off, the ambient-only elements never show and the active layout is
unchanged. IOB, COB, battery and steps are editable; the dial, date,
weather and calendar line stay fixed. Tapping the dial opens JugglucoNG.

### Check: Meridian, Porcelain, Aurora in the same APK

**Result:** they cannot ship as three more simultaneously selectable
watch faces in the picker of the same APK. Wear OS 6 gives each app
exactly **one** Watch Face Push slot (checked against Android developer
documentation and reports from other Wear apps). One APK can bundle
several WFF packages in `assets`, but only one of them can occupy the
slot.

Possible routes and effort:

1. **WFF Flavors in one package:** Meridian, Porcelain and Aurora as
   styles inside the same face (switched in the face editor, one picker
   entry). Roughly 3–5 days: three WFF layouts, app bitmaps for the
   dynamic parts, flavors and tests. No separate picker entries.
2. **Slot swap from the phone:** build several WFF packages and tokens,
   pick one on the phone and replace the single slot through Watch Face
   Push. Roughly 3–5 more days, but only one face is visible at a time
   and swapping resets that face's editor settings; not “selectable at
   the same time”.
3. **Separate companion APK** as a second app with its own push slot:
   its own build/store effort, still one slot per app.
4. **Sideload** the three packages: rejected on the Xiaomi Watch 5
   because it locks the picker after selection.

Wellen remains the one bundled variant; Meridian, Porcelain and Aurora
were only checked, not built.
