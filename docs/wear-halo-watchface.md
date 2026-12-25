# Halo Ziffernblatt — Umsetzung und Entscheidungen

## Deutsch

Halo ist jetzt das gebündelte WFF-v4-Ziffernblatt der Wear-App
(`watchface/`, Paket `tk.glucodata.ng.watchfacepush.glucose`,
Version 21 / 1.18). Die Lieferung bleibt Watch Face Push über
`assets/default_watchface.apk`; das Ziffernblatt wird nicht per
Sideload installiert.

### Gestaltung und Werte

- **Zielring um den Wert:** `BundledFaceValueDataSourceService` rendert
  ein transparentes 450-px-Bild (randnah bis an den Rand des runden Displays) mit 260°-Zielring, Zielband aus den
  echten Grenzwerten der App, Grenzwert-Beschriftung, Status-Pille
  (lokalisiert: Im Ziel / Hoch / Tief), großem Wert, Trendpfeil der
  App, Einheit und Alters-Pille. Der Marker sitzt auf dem Ring an der
  Stelle des aktuellen Werts. Fehlt ein Wert, erscheinen ein
  Strich und „Kein Wert“ statt eines alten Werts.
- **Zwei Mini-Ringe:** IOB (blau) und COB (amber) sitzen unter dem
  Dial in festen Ringkörpern; die Werte kommen aus den vorhandenen
  Journal-Providern. Die Ringe sind bewusst keine Fortschrittsbögen:
  IOB und COB haben kein natürliches Maximum, ein Bogen bräuchte eine
  erfundene Skala. Der Wert im Ring ist der echte Wert mit Einheit.
- **Datum:** Systemquelle `DAY_AND_DATE`, zentriert unter der Uhrzeit.
- **Wetter:** WFF-Wetterquelle mit Bedingung und Temperatur
  (`Bedingung · 4°`), ausgeblendet wenn nicht verfügbar; in der
  Ziffernblatt-Bearbeitung abschaltbar.
- **Kalender:** Nächster Termin über die Wear-OS-Systemquelle
  `NEXT_EVENT` in einer ruhigen Zeile über der Fußzeile. Ohne Termin
  bleibt die Zeile leer. Die Quelle braucht die
  Komplikations-Berechtigung des Systems auf der Uhr; bis zur Freigabe
  bleibt die Zeile leer. Die App liest keine Telefon-Kalender.
- **Schritte und Batterie:** Systemquellen `STEP_COUNT` und
  `WATCH_BATTERY`, kompakt in der Fußzeile.
- **Nicht übernommen:** Ein Delta wie „Δ +0,3“ stand in der Vorlage,
  ist aber in den Komplikationsdaten nicht zuverlässig verfügbar
  (nur Trendrate und Alter). Statt eines erfundenen Deltas zeigt Halo
  Alter und Trendpfeil.

### Ambient und Bedienung

Immer-An-Zeit ist eine Systemoption. Ist sie eingeschaltet, zeigt Halo
einen rein schwarzen Hintergrund, Uhrzeit und den gedimmten Halo-Dial.
Ein dünner, vollständiger Ring liegt im Ambient hinter dem Dial und
schließt die offene Lücke des aktiven Zielbogens; der Ring wirkt also
nicht abgeschnitten. Datum, Wetter, Schritte, Batterie, Kalender und
die Mini-Ringe für IOB und COB bleiben mit reduzierter Deckkraft lesbar
bzw. erkennbar. Der große Hintergrund mit Raster und Glühen bleibt aus.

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

Halo selbst bleibt die eine gebündelte Variante; Meridian, Porcelain
und Aurora wurden nur geprüft, nicht gebaut.

---

# Halo watch face — implementation and decisions

## English

Halo is now the bundled WFF v4 watch face of the Wear app (`watchface/`,
package `tk.glucodata.ng.watchfacepush.glucose`, version 21 / 1.18).
Delivery stays on Watch Face Push through
`assets/default_watchface.apk`; the face is not sideloaded.

### Design and values

- **Target ring around the value:** `BundledFaceValueDataSourceService`
  renders a transparent 450 px bitmap that reaches the edge of the round display, with a 260° target ring, the
  in-range band from the app's real target limits, limit labels, a
  localized state pill (In range / High / Low), the large reading, the
  app's trend arrow, unit and age pill. The marker sits on the ring at
  the current value. A missing reading shows a dash and the localized
  “No value” state instead of a stale number.
- **Two mini rings:** IOB (blue) and COB (amber) sit below the dial in
  fixed ring bodies, fed by the existing journal providers. They are
  deliberately not progress arcs: IOB and COB have no natural maximum,
  so an arc would need an invented scale. The ring text is the real
  value with its unit.
- **Date:** system `DAY_AND_DATE` source, centered under the time.
- **Weather:** WFF weather source with condition and temperature
  (`condition · 4°`), hidden when unavailable and switchable off in
  the face editor.
- **Calendar:** next event through the Wear OS system source
  `NEXT_EVENT` on one quiet line above the footer. It stays blank when
  there is no event. The source needs the watch's complication-data
  permission; until it is granted the line stays empty. The app does
  not read phone calendars directly.
- **Steps and battery:** system `STEP_COUNT` and `WATCH_BATTERY`
  sources in the compact footer.
- **Left out:** the template's delta (“Δ +0,3”) is not reliably
  available in the complication data (only trend rate and age). Halo
  shows the age and trend arrow instead of inventing a delta.

### Ambient and interaction

Always-on is a system option. When it is on, Halo shows a pure black
background, the dimmed clock and the dimmed Halo dial. A thin complete
ring sits behind the dial in ambient mode and closes the open gap of the
active target arc, so the ring does not look cut off. Date, weather,
steps, battery, calendar and the twin IOB/COB rings remain visible and
readable at reduced alpha. The large backdrop with raster and glow stays
off.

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

Halo remains the one bundled variant; Meridian, Porcelain and Aurora
were only checked, not built.
