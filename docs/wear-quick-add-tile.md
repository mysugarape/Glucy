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
- **Glas-Buttons:** Jeder feste Wert ist ein Glas-Button mit Glasverlauf,
  Lichtkante und Fuge. Eine kleine Reiter-Kapsel mit Kern und Schein markiert
  den Wert: Blau (`CHROME`) für Insulin, Amber (`HIGH`) für Kohlenhydrate.
  Label in der Akzentfarbe, großer Wert in der Lese-Farbe. Die Beschriftung
  bleibt groß (Kopf-Pille 16,4er-Schrift, Name 15–21er-Schrift, Wert mit
  Einheit 26–56er-Schrift, leicht schmaler gesetzt). Gerendert wird in
  `WellenQuickTileBitmap.kt` (450er-Designraum, auf die Kachelgröße skaliert).

### Drei Layout-Varianten (umschaltbar)

Devs Rückmeldung: Die Funktion geht, aber die Buttons und ihre Anordnung
passten nicht sauber in die runde Kachel. Hintergrund, Farben, Glasflächen,
Reiter-Kapsel und Kopf-Pille bleiben; neu sind Button-Form, Anordnung und
Trefferflächen. Alle drei Varianten liegen im selben Code und lassen sich mit
einer Zeile umschalten: `QuickTileFrame.variant` in `QuickTileFrame.kt`
(Enum `QuickTileVariant`). Gesetzt ist vorerst `STACKS` (Etagen); nach Devs
Wahl wird die gewählte Variante als Standard gesetzt und die Wear-App gebaut.

- **Geometrie:** Alle Buttons liegen im 450er-Designraum und bleiben innerhalb
  eines sicheren Radius von 212 px, also mit Abstand zum runden Rand. Die
  Trefferflächen sind Button-Form plus schmaler Rand und überlappen nie.
  `QuickTileFrame.hitRows(...)` liefert dieselben Flächen als Zeilen für das
  Kachel-Layout in `QuickTileService`, damit Bild und Tippziele deckungsgleich
  sind. Jede Variante trägt 4, 5 und 6 Werte.
- **A · Etagen (`STACKS`, id `etagen`):** Zwei Spalten Glas-Kapseln. 4 Werte
  in 2 Reihen, 5–6 Werte in 3 Reihen; bei 5 liegt der letzte Wert mittig.
  Jede Reihe wird so breit, wie es der runde Rand zulässt (oben und unten
  schmaler). Name oben (17–19 px), Wert unten (40–56 px). Die ganze Kapsel
  plus Rand ist antippbar.
- **B · Knöpfe (`BUTTONS`, id `knoepfe`):** Runde Glas-Buttons mit Kapsel,
  Name (17–21 px) und Wert (34–43 px) innen. 4 Werte in 2×2 großen Knöpfen
  (130 px), 5 Werte als 2–2–1, 6 Werte in 3 Reihen mit außen engeren Knöpfen
  (103 px), sodass der Kranz dem Kreis folgt. Antippbar ist das ganze Quadrat
  um den Knopf, also auch die Ecken neben der Glasscheibe.
- **C · Zeilen (`LIST`, id `zeilen`):** Eine Spalte Glas-Balken, 4 bis 6
  Zeilen untereinander. Die Breite folgt dem Kreis (Mitte 333 px, oben und
  unten schmaler). Senkrechte Reiter-Kapsel links, Name links (15–20 px) und
  Wert rechts (26–40 px) auf einer Linie. Die ganze Zeile plus kleiner Rand
  ist antippbar.
- **Vorschau:** https://glucy-schnellwahl-kachel-lklwym-preview.freebuff.site
  zeigt die drei Layouts nebeneinander mit Umschalter für 4, 5 und 6 Werte,
  Schalter für die Trefferflächen und Tipp-Test. Die Seite ist ein
  HTML-Nachbau des Kotlin-Renderers (gleiche Maße, Farben und Trefferflächen),
  kein Screenshot von der Uhr.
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
- **Glass buttons:** Each fixed value is a glass button with glass gradient,
  light edge and joint. A small Reiter capsule with core and glow marks the
  value: chrome blue (`CHROME`) for insulin, amber (`HIGH`) for carbs. Label
  in the accent colour, big value in reading ink. Text stays large (header
  pill 16.4 px, name 15–21 px, value with unit 26–56 px, set slightly
  narrower). Drawn in `WellenQuickTileBitmap.kt` (450 px design space, scaled
  to the tile size).

### Three layout variants (switchable)

Dev's feedback: the function works, but the buttons and their arrangement did
not fit cleanly into the round tile. Background, colours, glass surfaces,
Reiter capsule and header pill stay; button shape, arrangement and hit areas
are new. All three variants live in the same code and switch with one line:
`QuickTileFrame.variant` in `QuickTileFrame.kt` (enum `QuickTileVariant`).
`STACKS` (Etagen) is set for now; after Dev's choice the picked variant
becomes the default and the Wear app gets built.

- **Geometry:** All buttons live in the 450 px design space and stay inside a
  212 px safe radius, so they keep a margin to the round rim. Hit areas are
  the button shape plus a small margin and never overlap.
  `QuickTileFrame.hitRows(...)` returns the same areas as rows for the tile
  layout in `QuickTileService`, so image and tap targets match. Every variant
  supports 4, 5 and 6 values.
- **A · Etagen (`STACKS`, id `etagen`):** Two columns of glass capsules. Four
  values in 2 rows, five or six in 3 rows; with five the last value is
  centred. Every row is as wide as the round rim allows (narrower top and
  bottom). Name on top (17–19 px), value below (40–56 px). The whole capsule
  plus margin is tappable.
- **B · Knöpfe (`BUTTONS`, id `knoepfe`):** Round glass buttons with capsule,
  name (17–21 px) and value (34–43 px) inside. Four values in a 2×2 grid of
  large buttons (130 px), five as 2–2–1, six in 3 rows with outer buttons
  closer together (103 px) so the cluster follows the circle. The whole
  square around a button is tappable, including the corners beside the glass
  disc.
- **C · Zeilen (`LIST`, id `zeilen`):** One column of glass bars, 4 to 6 rows
  stacked. Width follows the circle (middle 333 px, narrower top and bottom).
  Vertical Reiter capsule on the left, name on the left (15–20 px) and value
  on the right (26–40 px) on one line. The whole row plus a small margin is
  tappable.
- **Preview:** https://glucy-schnellwahl-kachel-lklwym-preview.freebuff.site
  shows the three layouts side by side with a 4, 5, 6 value switcher, a hit
  area toggle and a tap test. The page is an HTML replica of the Kotlin
  renderer (same sizes, colours and hit areas), not a screenshot from the
  watch.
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
