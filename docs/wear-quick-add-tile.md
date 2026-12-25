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
- **Fuge-Glas-Kacheln:** Jeder feste Wert sitzt in einer Glas-Kachel mit
  Glasverlauf, Lichtkante und Fuge. Eine kleine Reiter-Kapsel mit Kern und
  Schein markiert die Spalte: Blau (`CHROME`) für Insulin, Amber (`HIGH`) für
  Kohlenhydrate. Label in der Akzentfarbe, großer Wert in der Lese-Farbe.
  Die Beschriftung ist deutlich größer als in der ersten Fassung: Kopf-Pille
  mit 16,4er-Schrift, Name mit 16–18er-Schrift und der Wert mit Einheit mit
  40–56er-Schrift (leicht schmaler gesetzt, damit Menge und Einheit in die
  Kachel passen). Gerendert wird in `WellenQuickTileBitmap.kt`
  (450er-Designraum, auf die Kachelgröße skaliert).
- **Kurzer Tipp:** Ein Tipp auf eine Glas-Kachel startet wie bisher
  `QuickAddActivity`, die den Wert sofort in die Journal-Warteschlange legt
  und eine kurze Bestätigung zeigt. Insulinwerte tragen ihre `presetId`
  mit, damit das Handy die Dosis der Insulinart zuordnet (inklusive
  IOB-Kurve). Die Werte liegen lokal auf der Uhr und funktionieren auch
  ohne Handy in der Nähe (Outbox).
- **Kopf antippen:** Ein Tipp auf die Kopf-Pille öffnet die Bearbeitung
  (Route `quicktile`) in der App.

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
- **Fuge glass tiles:** Each fixed value sits in a glass tile with glass
  gradient, light edge and joint. A small Reiter capsule with core and glow
  marks the column: chrome blue for insulin, amber for carbs. Label in the
  accent colour, big value in reading ink. The text is clearly larger than in
  the first version: header pill at 16.4 px, name at 16–18 px and the value
  with unit at 40–56 px (set slightly narrower so amount and unit fit the
  tile). Drawn in `WellenQuickTileBitmap.kt` (450 px design space, scaled to
  the tile size).
- **Short tap:** A tap on a glass tile starts `QuickAddActivity` as before,
  which puts the value straight into the journal outbox and shows a short
  confirmation. Insulin values carry their `presetId`, so the phone links the
  dose to the insulin type (including the IOB curve). Values live on the watch
  and work without a phone nearby (outbox).
- **Tap the header:** A tap on the header pill opens the editor (route
  `quicktile`) in the app.

### Editing (`QuickTileSettingsScreen`)

- **Insulin type:** List from the phone's insulin library, plus "Own name" for
  manual entry. The amount steps in 0.5 U.
- **Food:** List from the food library (name and carbs, with reference amount
  when present). Carbs are prefilled and can be adjusted in 5 g steps.
- The screen requests a fresh journal sync on open
  (`WearJournalSync.requestSync()`) and shows the lists live.
- Values stay in watch storage (`QuickAddTileConfig`, format with `presetId`;
  old entries without an id still load).
