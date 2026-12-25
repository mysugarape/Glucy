# Glucy Wellen watch face for Wear OS

Wellen Amber (with the Reiter marker) is the bundled watch face in
[Watch Face Format](https://developer.android.com/training/wearables/wff)
(WFF v4), because the legacy code-drawn Juggluco watch face does not
appear in the watch-face picker on Wear OS 6 — verified on a Xiaomi
Watch 5, where the Wear OS app and its complications work but the old
face cannot be selected.

The face is delivered through
[Watch Face Push](https://developer.android.com/training/watch-face-push):
every wear build bundles it as `assets/default_watchface.apk` with a
validation token in the app manifest
(`DEFAULT_WATCHFACE_VALIDATION_TOKEN`), so the system installs it
alongside the app and it appears in the picker carousel like a Play
watch face. It is not set active automatically; the user picks it in
the picker. When the app is updated with a newer bundled face,
`BundledWatchFaceReceiver` pushes the update on
`MY_PACKAGE_REPLACED`.

A standalone sideloaded WFF package is deliberately not shipped: on
the Xiaomi Watch 5 (Wear OS 6) it installs, appears in the picker,
can be selected and shows the face — but after selecting it,
no other watch face can be selected any more, and the picker only
recovers after uninstalling the face package (verified on device,
three times, including a build with no declared category,
`Editable=false` and fixed slots). Watch Face Push is the supported
installation route outside Play.

The face package itself is resource-only
(`<app package>.watchfacepush.glucose`, `android:hasCode="false"`, no
permissions). It never talks to the sensor and cannot disturb the
running app.

## What Wellen shows

- **Wellen dial** — `BundledFaceValueDataSourceService` draws one
  opaque 450 px photo image with the complete composition: the night-blue
  field with the quiet dot raster (twenty rings, odd rings offset by half
  a step), a 236° spectrum ring from 152° to 388° around the dial with a
  dark channel and soft glow, the open gap at the bottom centre, tick
  marks and limit labels (3.9 / 10.0 in mmol/L, or the app's current
  target limits). The ring colour runs as a `SweepGradient` in the
  Android canvas: rose-red → mint in range → sage green → light gold →
  amber → rose-red at the very top.
- **Reiter marker** — a glowing capsule sits on the ring at the current
  value, like a slider knob: amber rim, bright core and a soft glow.
  Its colour follows the value's place on the ring — rose-red when low
  or at the very top, mint in range, amber when high. A missing reading
  removes the marker, shows a dash and the localized “No value” state
  instead of a stale value.
- **State, value, trend and age** — the state pill (`In range` / `High`
  / `Low`, localized), the large reading, the app's trend arrow, the
  unit and the age pill (`N min ago`, localized) sit in the centre, in
  the palette of the current value position. Below left the real 24 h
  time in range reads `In range 82 %` (or `—` without history), taken
  from the last 24 hours of readings and cached for five minutes.
- **Glass discs** — battery on the left and weather on the right sit in
  two glass discs with a glass seam (Fuge), hairline ring and icons. The
  battery icon fill follows the system battery level; the percentage
  comes from `WATCH_BATTERY`. Weather shows the temperature (`4°`) and
  hides when WFF reports weather unavailable or `showWeather` is off.
- **Fuge glass tile** — the rounded glass tile at the bottom carries the
  seam line and the divider between the left clock column and the right
  column with next event (`Event`) and steps (`Steps`), labels localized.
- **Top line** — fixed coloured labels `IOB` (blue), `·` and `COB`
  (amber) with the values from `JournalIobDataSourceService` and
  `JournalCobDataSourceService`.
- **Date** — the system day/date source uses the device's regional
  formatting, centered under the time.
- **Calendar** — the next event uses the Wear OS system source
  `NEXT_EVENT` in the right column of the tile. It stays blank when
  there is no event, and it needs the watch's complication-data
  permission for calendar (`RECEIVE_COMPLICATION_DATA` / the system
  permission prompt). Calendar is not drawn by the app itself and does
  not read phone calendars directly.

The editable slots are IOB, COB, battery and steps; the Wellen dial,
date, weather and calendar line stay fixed. Typography is IBM Plex
Sans, the font the app ships: the WFF package carries two static
weights in `res/font/` (Light for the clock and captions, Bold for
values and labels), and the dial bitmap uses the app's variable font
`Common/src/main/res/font/ibm_plex_sans_var.ttf` (SIL Open Font
License 1.1, named in the fonts' name tables).

Active mode shows the full Wellen composition. Ambient mode keeps the
same information in a quiet, low-power form: a pure black background,
the dimmed Wellen dial at alpha 150, the clock at reduced alpha, and
readable date, weather, top IOB/COB line, calendar, steps and battery
at reduced alpha. All ambient changes use zero transition duration,
there are no animations, seconds or extra wake timers, and the bitmap
redraws only when the complication data changes; Wear OS updates the
ambient clock once per minute. When the system Always-on setting is
off, none of the ambient-only elements show. The dial tap opens
JugglucoNG; the other slots use their own provider's tap action.

## Build

The Gradle build does this per wear variant (see `Common/build.gradle`):
`watchface/build.sh` builds the face with `aapt2` for the variant's
applicationId — so `.debug`/`.dub`/`.dub2` builds bundle a face whose
package and preset providers match their own app package — signs it
with the app's signing config, and validates it with Google's
`validator-push-cli`. The validation token is bound to the exact APK
and app package, so it is generated at build time into a generated
`default_wf_token` string resource and never committed. A validation
failure fails the wear build, so CI assembling the wear variants also
proves the face builds and validates.

Manual build of just the face package:

```sh
bash watchface/build.sh
```

Output: `watchface/build/default_watchface.apk`, signed with a
throwaway key unless `KEYSTORE_*` is set. That output is for
inspection only — do not sideload it (see above); install the wear
app and let the system install the bundled face.

`scripts/tests/test_watchface.py` checks the format structure, that
the preset providers exist in the wear manifest with matching types,
that every shipped locale has the strings, that the build script,
manifest, Gradle wiring and the update receiver agree on package
names and version, and that no standalone face artifact is produced.

## Install

1. Install the JugglucoNG Wear OS app on the watch (Wear OS 6). The
   face is installed with it; nothing else to install.
2. On the watch, long-press the current watch face, swipe to the end,
   tap `+ / Add new` and choose **Glucy Wellen**.
3. Switching back to another face works the same way; if it does not,
   that is a bug — uninstalling the wear app removes the face too.

Notes from hardware testing (Xiaomi Watch 5, Wear OS 6):

- Long-pressing the face shows only favourite faces. Other faces are
  not deleted; they are at the end of that list under
  `+ / Add new`, or in **Settings → Display → Watch face**.
- The standalone packages first declared the sample's literal
  `CATEGORY_EMPTY` and `Editable=true` with customizable slots, then
  no category with `Editable=false` and fixed slots; both locked the
  picker after selection until uninstall. The face therefore still
  declares no category and is delivered by Watch Face Push, not
  sideloaded. It is editable again, but only the IOB/COB values and
  the battery/steps slots are customizable; the Wellen dial, date,
  weather and calendar line stay fixed to their providers. Switching
  away from the pushed face in the picker still needs confirming on
  the Xiaomi Watch 5 once a build carries it.
- WFF crops slot content to the slot's `BoundingBox`. Build 125 gave
  the dial slot a small tap box (130, 88, 270 × 232) and the watch cut
  the 450 px dial image to a centre rectangle: the rest of the ring,
  the glass discs, the tile, the Reiter marker and the in-range line
  were missing. Slot 5 now declares the full face (0, 0, 450 × 450);
  the other slots keep small, disjoint boxes.
- After installing with wireless debugging, turn **Wireless
  debugging** and **ADB debugging** back off on the watch.

## Limitations

- Watch Face Push requires Wear OS 6. The face package itself needs
  API 36 or newer (WFF v4); on older watches the legacy face and the
  complications remain the options, and the bundled APK is simply
  never installed.
- Wear OS 6 allows one Watch Face Push slot per app; Wellen uses it, so
  a second pushed face cannot coexist with it in the same app.
- The value refreshes with the complications, roughly once a minute,
  not every second. The bitmap is redrawn only when complication data
  changes; there are no timers or animations in the face.
- The calendar line depends on the Wear OS `NEXT_EVENT` system source
  and its permission; it is not an in-app calendar reader.
- The 24 h time-in-range value comes from the app's stored history; with
  no readings it shows `—` instead of an invented percentage.
