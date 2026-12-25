# Glucy Halo watch face for Wear OS

Halo is the bundled watch face in [Watch Face Format](https://developer.android.com/training/wearables/wff)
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

## What Halo shows

- **Halo dial** — `BundledFaceValueDataSourceService` draws one
  transparent 450 px photo image: a 260° target ring around the value
  with the in-range band (real target limits in the current unit),
  limit labels, state pill (`In range` / `High` / `Low`, localized),
  the reading with the app's trend arrow, unit and age pill. The glass
  disc, ring, marker and pills sit on the WFF night-blue backdrop with
  a quiet dot raster, soft halo glow and two hairline rings. A missing
  reading replaces the number and marker with a dash and the
  localized “No value” state instead of a stale value.
- **Twin mini rings** — IOB and COB sit below the dial in two small
  ring bodies (blue for IOB, amber for COB), fed by the existing
  `JournalIobDataSourceService` and `JournalCobDataSourceService`
  short-text providers. The rings are a fixed part of the Halo
  design, not a progress bar: IOB and COB have no natural maximum, so
  a progress arc would need an invented scale. The ring text shows the
  app's real value with its unit.
- **Date** — the system day/date source uses the device's regional
  formatting, centered under the time.
- **Weather** — WFF's native weather source shows condition and
  temperature (`condition · 4°`) under the date. It hides itself when
  WFF reports weather unavailable, and can be switched off in the
  face editor.
- **Calendar** — the next event uses the Wear OS system source
  `NEXT_EVENT` in a single quiet line above the footer. It stays
  blank when there is no event, and it needs the watch's
  complication-data permission for calendar (`RECEIVE_COMPLICATION_DATA`
  / the system permission prompt); until then that line stays empty.
  Calendar is not drawn by the app itself and does not read phone
  calendars directly.
- **Footer** — battery and step count keep their system providers
  (`WATCH_BATTERY`, `STEP_COUNT`) in a compact centered line.

The editable slots are IOB, COB, battery and steps; the Halo dial,
date, weather and calendar line stay fixed. Typography is IBM Plex
Sans, the font the app ships, as two static weights in `res/font/` —
Light for the clock and captions, Bold for the dial values and tiny
labels. The static files were instantiated from the app's variable
font (`Common/src/main/res/font/ibm_plex_sans_var.ttf`, SIL Open Font
License 1.1, named in the fonts' name tables).

Active mode shows the full Halo composition. Ambient mode keeps the
same information in a quiet, low-power form: a pure black background,
the dimmed Halo dial and clock, a complete thin ring behind the dial
(so the open gauge arc does not look cut off), and readable date,
weather, steps, calendar, battery and twin IOB/COB rings at reduced
alpha. The large backdrop stays off. All ambient changes use zero
transition duration, and the face has no animations, seconds or extra
wake timers; Wear OS updates the ambient clock once per minute. When
the system Always-on setting is off, none of the ambient-only elements
show. The dial tap opens JugglucoNG; the other slots use their own
provider's tap action.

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
   tap `+ / Add new` and choose **Glucy Halo**.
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
  sideloaded. It is editable again, but only the IOB/COB rings and
  battery/steps footer are customizable; the Halo dial, date, weather
  and calendar line stay fixed to their providers. Switching away from
  the pushed face in the picker still needs confirming on the Xiaomi
  Watch 5 once a build carries it.
- After installing with wireless debugging, turn **Wireless
  debugging** and **ADB debugging** back off on the watch.

## Limitations

- Watch Face Push requires Wear OS 6. The face package itself needs
  API 36 or newer (WFF v4); on older watches the legacy face and the
  complications remain the options, and the bundled APK is simply
  never installed.
- Wear OS 6 allows one Watch Face Push slot per app; Halo uses it, so
  a second pushed face cannot coexist with it in the same app.
- The value refreshes with the complications, roughly once a minute,
  not every second.
- The calendar line depends on the Wear OS `NEXT_EVENT` system source
  and its permission; it is not an in-app calendar reader.
- IOB/COB mini rings show the value, not a progress arc; the journal
  totals have no natural maximum to scale against.
