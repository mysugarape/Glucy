# Schnell-Kachel: Insulin- und Lebensmittelbibliothek im Wellen-Design

## Deutsch

Die Kachel **„Schnell eintragen“** auf der Uhr trägt jetzt dasselbe Design wie
das Ziffernblatt und die Glukose-Kachel („Glucy Wellen“). Dev legt vier bis
sechs feste Werte fest und trägt sie weiter mit einem kurzen Tipp ein.

### Woher die Werte kommen

- **Insulinbibliothek (Handy-App):** Die Tabelle `journal_insulin_presets`
  enthält die Insulinarten mit Name, ID und IOB-Kurve. Der bestehende
  Journal-Austausch (`WearJournalSync`) schickt alle nicht archivierten
  Sorten bei jedem Serve als `Preset` an die Uhr; die Uhr hat sie im
  Journal-Cache (`WearJournalSync.cached().presets`).
- **Lebensmittelbibliothek (Handy-App):** Die Tabellen `journal_foods` und
  die Detaildaten der Lebensmittelbibliothek liefern Name, Kohlenhydrate,
  Eiweiß, Fett, Referenzmenge und Absorptionsdauer. Der Serve schickt bis zu
  40 nicht archivierte Lebensmittel (`WearJournalSync.foods`), sortiert nach
  Nutzung.
- **Nicht übertragen:** Die Insulinbibliothek hat keine feste Dosis je Sorte
  (das Einheiten-Feld kommt als `NaN`), deshalb legt Dev die Menge auf der
  Uhr fest. Von Lebensmitteln fehlen Portionen, Marke, Barcode und letzte
  Menge; die Uhr bekommt nur die Kohlenhydrate zur Referenzmenge.
- **Grenzen:** Beide Listen brauchen ein eingeschaltetes Journal auf dem
  Handy und mindestens einen Sync. Ohne Bibliothek (oder bei getrenntem
  Handy) bleibt die manuelle Namenseingabe. Ein Lebensmitteleintrag wird als
  Kohlenhydrate mit dem Lebensmittelnamen als Titel eingetragen; das Handy
  verknüpft von der Uhr aus keine `foodId` (gleiches Verhalten wie „Mahlzeiten“
  im Uhr-Journal).

### Kachel (`QuickTileService`)

- **Design:** Wie Ziffernblatt und Glukose-Kachel: nachtblaues Rundfeld mit
  Lichtschein, Punktraster und Wellenlinien (`WellenDesign`). Oben eine
  Glas-Pille mit Mint-Punkt und der Beschriftung „Schnell eintragen“.
- **Glas-Kapseln:** Jeder feste Wert ist eine Glas-Kapsel mit Glasverlauf,
  Lichtkante und Fuge. Eine kleine Reiter-Kapsel mit Kern und Schein markiert
  den Wert: Blau (`CHROME`) für Insulin, Amber (`HIGH`) für Kohlenhydrate.
  Label in der Akzentfarbe, großer Wert in der Lese-Farbe. Gerendert wird in
  `WellenQuickTileBitmap.kt` (450er-Designraum, auf die Kachelgröße skaliert).
- **Kurzer Tipp:** Ein Tipp auf eine Glas-Kapsel startet wie bisher
  `QuickAddActivity`, die den Wert sofort in die Journal-Warteschlange legt
  und eine kurze Bestätigung zeigt. Insulinwerte tragen ihre `presetId`
  mit, damit das Handy die Dosis der Insulinart zuordnet (inklusive
  IOB-Kurve). Die Werte liegen lokal auf der Uhr und funktionieren auch
  ohne Handy in der Nähe (Outbox).
- **Kopf antippen:** Ein Tipp auf die Kopf-Pille öffnet den manuellen
  Eintrag (Route `quickadd`). Die festen Werte werden weiter unter
  Einstellungen → Schnell-Kachel bearbeitet.

### Manueller Eintrag (`QuickAddEntryScreen`)

- **Auslöser:** Die Kopf-Pille der Kachel startet `QuickAddActivity` mit
  `SLOT_ENTRY`; die Activity öffnet die Route `quickadd` in der App.
- **Schritt 1:** Insulinart aus der Insulinbibliothek der Handy-App
  (Favoriten zuerst) oder Kohlenhydrate. Ohne Insulinbibliothek gibt es
  einen Eintrag „Insulin“ ohne Vorlagen-ID.
- **Schritt 2:** Menge mit der Krone (Drehrad), den Tasten −/+ oder beidem:
  0,5-U-Schritte von 0,5 bis 30 U beim Insulin, 5-g-Schritte von 5 bis
  200 g bei Kohlenhydraten. „Speichern“ legt den Eintrag über dieselbe
  Journal-Outbox (`WearJournalSync.sendAdd`) an; die Insulinart wird als
  `presetId` mitgegeben.
- **Krone und Zurück:** Die Krone ändert den Wert, sobald der Bildschirm
  den Fokus hat. Der Zurück-Pfeil oder System-Zurück führt von Schritt 2
  zurück zu Schritt 1. Die festen Werte der Kachel bleiben unverändert.

### Drei Etagen-Varianten (umschaltbar)

Devs Rückmeldung nach der ersten Vorschau: Die Richtung Etagen (A) passt und
ist die Basis. Auf dem Etagen-Layout (zwei Spalten Glas-Kapseln, Reihenbreite
folgt dem runden Rand; 4 Werte in 2 Reihen, 5–6 in 3 Reihen, der 5. Wert
mittig) liegen jetzt drei neue Ausgestaltungen. Hintergrund, Farben, Gläser,
Reiter-Kapsel und Kopf-Pille bleiben. Umschalten mit einer Zeile:
`QuickTileFrame.variant` in `QuickTileFrame.kt` (Enum `QuickTileVariant`).
Dev hat `STRUCTURE` (Gliederung) gewählt und freigegeben; sie ist als
Standard gesetzt und wird so gebaut.

- **Geometrie und Trefferflächen:** Alle drei Varianten bleiben im
  450er-Designraum. Gliederung und Tiefe teilen das Etagen-Raster (sicherer
  Radius 212 px); Kompakt rückt näher an den Rand (217 px), mit kleineren
  Lücken (9 px quer, 8–11 px hoch) und größeren Kapseln. Trefferflächen sind
  Kapselform plus schmaler Rand und überlappen nie.
  `QuickTileFrame.hitRows(...)` liefert dieselben Flächen als Zeilen für das
  Kachel-Layout in `QuickTileService`, damit Bild und Tippziele deckungsgleich
  sind. Jede Variante trägt 4, 5 und 6 Werte.
- **A · Gliederung (`STRUCTURE`, id `gliederung`, von Dev gewählt):** Mehr
  Struktur in jeder Kapsel: dunkle Kopfleiste mit senkrechter Reiter-Kapsel
  und Namen, dann die Wertzone mit großer Zahl in Lese-Farbe und kleinerer
  Einheit in Akzentfarbe. Die Kapseln stehen ohne Linien darunter nur mit
  Abstand untereinander (keine Trennlinie, keine Glas-Stufe). Name
  16,5–19 px, Zahl 42–58 px, Einheit 52 % der Zahl.
- **B · Kompakt (`COMPACT`, id `kompakt`):** Ruhiger und dichter: Kapseln
  näher am Rundrand, größere Werte (4 Werte: 64 px, 5–6 Werte: 46 px), weniger
  Rand (8 px innen), flaches Glas ohne Schein und ohne Lichtkante,
  Reiter-Kapsel ohne Glow, Name leise in Grau (`DIM`, 15,5 px), Wert groß in
  Lese-Farbe.
- **C · Tiefe (`DEPTH`, id `tiefe`):** Mehr Kontrast und Tiefe: dunkleres
  Glas, kräftiger Rand in der Akzentfarbe (1,7 px, aktiv 2,4 px), helle
  Lichtkante, weicher Schatten unter jeder Kapsel, fetter Wert (42–58 px) mit
  Schatten. Die aktive Kapsel (der zuletzt eingetragene Wert, gemerkt in
  `QuickAddTileConfig.markActive`/`activeIndex` und in `QuickAddActivity`
  gesetzt) bekommt einen Haloschein, hellen Rand, helle Fläche und einen
  hellen Namen.
- **Vorschau:** https://glucy-schnellwahl-kachel-lklwym-preview.freebuff.site
  zeigt die drei Ausgestaltungen nebeneinander mit Umschalter für 4, 5 und 6
  Werte, Schalter für die Trefferflächen und Tipp-Test. In Variante C wechselt
  ein Tipp die aktive Kapsel. Die Seite ist ein HTML-Nachbau des
  Kotlin-Renderers (gleiche Maße, Farben und Trefferflächen), kein Screenshot
  von der Uhr.

### Bearbeiten (`QuickTileSettingsScreen`)

- **Insulinart:** Liste aus der Insulinbibliothek der Handy-App; zusätzlich
  „Eigener Name“ für manuelle Eingabe. Die Menge wird in 0,5-U-Schritten
  eingestellt.
- **Lebensmittel:** Liste aus der Lebensmittelbibliothek (Name und
  Kohlenhydrate, mit Referenzmenge wenn vorhanden). Die Kohlenhydrate werden
  vorbefüllt und lassen sich in 5-g-Schritten anpassen.
- Der Screen fordert beim Öffnen einen frischen Journal-Sync an
  (`WearJournalSync.requestSync()`) und zeigt die Listen live an.
- Die Werte werden weiter im Speicher der Uhr gehalten (`QuickAddTileConfig`,
  Format mit `presetId`; alte Einträge ohne ID bleiben lesbar).

## English

The **"Quick add"** watch tile now uses the same design as the watch face and
the glucose tile ("Glucy Wellen"). Dev defines four to six fixed values and
still logs them with one short tap.

### Where the values come from

- **Insulin library (phone app):** The `journal_insulin_presets` table holds
  the insulin types with name, id and IOB curve. The existing journal exchange
  (`WearJournalSync`) sends every non-archived type to the watch as a `Preset`
  on each serve; the watch keeps them in the journal cache
  (`WearJournalSync.cached().presets`).
- **Food library (phone app):** The `journal_foods` table and the food-library
  details provide name, carbs, protein, fat, reference amount and absorption
  time. The serve sends up to 40 non-archived foods (`WearJournalSync.foods`),
  sorted by use.
- **Not sent:** The insulin library has no fixed dose per type (the units field
  arrives as `NaN`), so Dev sets the amount on the watch. Foods arrive without
  portions, brand, barcode and last amount; the watch only gets the carbs for
  the reference amount.
- **Limits:** Both lists need the journal enabled on the phone and at least one
  sync. Without a library (or with the phone out of reach) the manual name
  entry stays. A food entry is logged as carbs with the food name as title; the
  phone stores no `foodId` from watch commands (same as "Meals" in the watch
  journal).

### Tile (`QuickTileService`)

- **Design:** Like the watch face and glucose tile: round night-blue field with
  halo, dot raster and wave lines (`WellenDesign`). On top a glass pill with a
  mint dot and the "Quick add" label.
- **Glass capsules:** Each fixed value is a glass capsule with glass gradient,
  light edge and joint. A small Reiter capsule with core and glow marks the
  value: chrome blue (`CHROME`) for insulin, amber (`HIGH`) for carbs. Label
  in the accent colour, big value in reading ink. Drawn in
  `WellenQuickTileBitmap.kt` (450 px design space, scaled to the tile size).
- **Short tap:** A tap on a glass capsule starts `QuickAddActivity` as before,
  which puts the value straight into the journal outbox and shows a short
  confirmation. Insulin values carry their `presetId`, so the phone links the
  dose to the insulin type (including the IOB curve). Values live on the watch
  and work without a phone nearby (outbox).
- **Tap the header:** A tap on the header pill opens the manual entry
  (route `quickadd`). The fixed values are still edited under Settings →
  Quick-add tile.

### Manual entry (`QuickAddEntryScreen`)

- **Trigger:** The tile header pill starts `QuickAddActivity` with
  `SLOT_ENTRY`; the activity opens the route `quickadd` in the app.
- **Step 1:** Insulin type from the phone insulin library (favourites
  first) or carbs. Without an insulin library a generic "Insulin" entry
  without a preset id is offered.
- **Step 2:** Amount with the crown (rotary input), the −/+ buttons or
  both: 0.5 U steps from 0.5 to 30 U for insulin, 5 g steps from 5 to
  200 g for carbs. Save writes one entry through the same journal outbox
  (`WearJournalSync.sendAdd`); the insulin type is carried as `presetId`.
- **Crown and back:** The crown changes the value while the screen has
  focus. The back arrow or system back returns from step 2 to step 1. The
  tile's fixed values stay unchanged.

### Three Etagen variants (switchable)

Dev's feedback after the first preview: the Etagen direction (A) fits and is
the basis. Three new designs now build on the Etagen layout (two columns of
glass capsules whose row widths follow the round rim; 4 values in 2 rows, 5–6
in 3 rows, the 5th value centred). Background, colours, glass surfaces, Reiter
capsule and header pill stay. Switch with one line: `QuickTileFrame.variant`
in `QuickTileFrame.kt` (enum `QuickTileVariant`). Dev chose `STRUCTURE`
(Gliederung) and approved it; it is set as default and is built this way.

- **Geometry and hit areas:** All three variants stay in the 450 px design
  space. Gliederung and Tiefe share the Etagen grid (212 px safe radius);
  Kompakt moves closer to the rim (217 px) with smaller gaps (9 px across,
  8–11 px high) and larger capsules. Hit areas are the capsule shape plus a
  small margin and never overlap. `QuickTileFrame.hitRows(...)` returns the
  same areas as rows for the tile layout in `QuickTileService`, so image and
  tap targets match. Every variant supports 4, 5 and 6 values.
- **A · Gliederung (`STRUCTURE`, id `gliederung`, chosen by Dev):** More
  structure inside each capsule: a dark header rail with a vertical Reiter
  capsule and the name, then the value zone with a big number in reading ink
  and a smaller unit in the accent colour. The capsules stand without lines
  below them, separated only by spacing (no divider, no glass step). Name
  16.5–19 px, number 42–58 px, unit 52 % of the number.
- **B · Kompakt (`COMPACT`, id `kompakt`):** Calmer and denser: capsules
  closer to the round rim, bigger values (4 values: 64 px, 5–6 values: 46 px),
  less padding (8 px inside), flat glass without glow and without highlight
  line, Reiter capsule without glow, name quiet in grey (`DIM`, 15.5 px),
  value large in reading ink.
- **C · Tiefe (`DEPTH`, id `tiefe`):** More contrast and depth: darker glass,
  a strong accent rim (1.7 px, active 2.4 px), a bright light edge, a soft
  shadow under each capsule, a bold value (42–58 px) with a shadow. The active
  capsule (the value logged last, stored in
  `QuickAddTileConfig.markActive`/`activeIndex` and set in `QuickAddActivity`)
  gets a halo glow, a bright rim, a bright surface and a bright name.
- **Preview:** https://glucy-schnellwahl-kachel-lklwym-preview.freebuff.site
  shows the three designs side by side with a 4, 5, 6 value switcher, a hit
  area toggle and a tap test. In variant C a tap changes the active capsule.
  The page is an HTML replica of the Kotlin renderer (same sizes, colours and
  hit areas), not a screenshot from the watch.

### Editing (`QuickTileSettingsScreen`)

- **Insulin type:** List from the phone's insulin library, plus "Own name" for
  manual entry. The amount steps in 0.5 U.
- **Food:** List from the food library (name and carbs, with reference amount
  when present). Carbs are prefilled and can be adjusted in 5 g steps.
- The screen requests a fresh journal sync on open
  (`WearJournalSync.requestSync()`) and shows the lists live.
- Values stay in watch storage (`QuickAddTileConfig`, format with `presetId`;
  old entries without an id still load).
