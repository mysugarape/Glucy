"""Structural checks for the Wellen Amber Watch Face Format package in watchface/.

These run in the plain-Python CI job (no Android SDK), so they cannot
replace the aapt2 build in the compile job or on-watch testing. What
they pin down is the contract that broke in the first hand-built test
package and would break silently again:

- only complication types that exist in Watch Face Format;
- every supported type has a rendering;
- the preset default providers are real complication services in the
  wear manifest, offering the preset type;
- every shipped locale has the watch-face strings;
- the build script agrees with the manifest on version and SDK
  levels, and with Common/build.gradle on the target SDK;
- the Wellen dial uses the dedicated bundled provider and its bitmap
  carries the wave backdrop, spectrum ring, Reiter marker, state, value
  and arrow;
- the complication data carries the reading's deadline, so an expired
  value cannot stay on the face;
- the face is delivered by Watch Face Push (bundled default face +
  validation token + update receiver), not as a standalone sideload;
- typography is the app's IBM Plex Sans as static Light/Bold files,
  the clock lighter than the value, and ambient mode dims the value
  and clock without transition animation;
- Wellen keeps its fixed dial, date, weather and calendar slots, and the
  editable IOB/COB values in the top line plus battery/steps slots stay
  within the round bezel;
- the dial slot's bounding box covers the whole face (WFF crops slot
  content to the bounding area) while the other slots stay disjoint;
- ambient mode dims the dial and keeps clock, date, weather, IOB/COB,
  calendar, steps and battery readable, with no animated or continuously
  updating elements.
"""

from pathlib import Path
import re
import subprocess
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
WATCHFACE = ROOT / "watchface"
ANDROID = "{http://schemas.android.com/apk/res/android}"

# Complication types defined by Watch Face Format. LARGE_IMAGE is the
# pre-AndroidX name for PHOTO_IMAGE and is not valid here.
WFF_TYPES = {
    "SHORT_TEXT",
    "LONG_TEXT",
    "MONOCHROMATIC_IMAGE",
    "SMALL_IMAGE",
    "PHOTO_IMAGE",
    "RANGED_VALUE",
    "GOAL_PROGRESS",
    "EMPTY",
}
# How the wear manifest's SUPPORTED_TYPES names map to WFF types.
LEGACY_TYPE_NAMES = {"LARGE_IMAGE": "PHOTO_IMAGE", "ICON": "MONOCHROMATIC_IMAGE"}


def parse(path):
    return ET.parse(path).getroot()


def wear_providers():
    """Component name -> set of WFF complication types it offers."""
    manifest = parse(ROOT / "Common/src/wear/AndroidManifest.xml")
    providers = {}
    for service in manifest.iter("service"):
        name = service.get(f"{ANDROID}name", "")
        for meta in service.iter("meta-data"):
            if meta.get(f"{ANDROID}name") == (
                "android.support.wearable.complications.SUPPORTED_TYPES"
            ):
                types = {
                    LEGACY_TYPE_NAMES.get(t.strip(), t.strip())
                    for t in meta.get(f"{ANDROID}value", "").split(",")
                    if t.strip()
                }
                providers[name] = types
    return providers


def slots_by_id(face):
    return {s.get("slotId"): s for s in face.iter("ComplicationSlot")}


def inside_bezel(x, y, w, h, margin=0):
    for px in (x - margin, x + w + margin):
        for py in (y - margin, y + h + margin):
            if (px - 225) ** 2 + (py - 225) ** 2 > 225 ** 2:
                return False
    return True


class WatchFacePackageTests(unittest.TestCase):
    def test_manifest_is_resource_only_wff(self):
        manifest = parse(WATCHFACE / "AndroidManifest.xml")
        self.assertEqual(
            manifest.get("package"), "tk.glucodata.ng.watchfacepush.glucose"
        )
        sdk = manifest.find("uses-sdk")
        self.assertGreaterEqual(int(sdk.get(f"{ANDROID}minSdkVersion")), 36)
        app = manifest.find("application")
        self.assertEqual(app.get(f"{ANDROID}hasCode"), "false")
        self.assertEqual(manifest.findall("uses-permission"), [])
        self.assertEqual(app.findall("service"), [])
        self.assertEqual(app.findall("activity"), [])
        props = {
            p.get(f"{ANDROID}name"): p.get(f"{ANDROID}value")
            for p in app.findall("property")
        }
        self.assertEqual(
            props.get("com.google.wear.watchface.format.version"), "4"
        )

    def test_empty_slots_use_literal_text_and_templates_have_parameters(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        for template in face.iter("Template"):
            self.assertTrue(template.findall("Parameter"), "WFF requires a Parameter in every Template")
        for slot in face.iter("ComplicationSlot"):
            empty = next(c for c in slot.findall("Complication") if c.get("type") == "EMPTY")
            expected = ["--"] if slot.get("slotId") == "5" else []
            self.assertEqual(expected, [f.text for f in empty.iter("Font")])

    def test_validator_parser_requires_explicit_success(self):
        token = "A" * 43 + "=:MS4xLjA="
        success = f"No failing checks detected, generated token: {token}\n"
        parser = WATCHFACE / "validator-token.sh"
        def parse_output(output):
            return subprocess.run(["bash", str(parser)], input=output, text=True, capture_output=True)
        valid = parse_output("Successful check: CheckSuccess{name=APK signature validation}\n" + success)
        self.assertEqual(valid.returncode, 0)
        self.assertEqual(valid.stdout, token)
        failure = (
            "Could not validate xml: The content of element 'Template' is not complete.\n"
            "Failed check: CheckFailure{name=Watch Face Format validator run, category=WATCH_FACE_FORMAT}\n"
        )
        for output in (
            failure, failure + success, "Successful check: category=WATCH_FACE_FORMAT\n",
            "No failing checks detected, generated token: category=WATCH_FACE_FORMAT\n",
            "No failing checks detected, generated token: \n", success + success,
            "Validation unsuccessful\n" + success,
        ):
            with self.subTest(output=output):
                result = parse_output(output)
                self.assertNotEqual(result.returncode, 0)
                self.assertEqual(result.stdout, "")

    def test_watch_face_info_is_editable_without_category(self):
        info = parse(WATCHFACE / "res/xml/watch_face_info.xml")
        self.assertEqual(info.find("Preview").get("value"), "@drawable/preview")
        # Editable is on so the IOB/COB values in the top line and the
        # battery/steps values in the tile and disc can be changed in the
        # editor; the dial, date, weather and calendar stay fixed.
        self.assertEqual(info.find("Editable").get("value"), "true")
        self.assertIsNone(info.find("Category"))
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        customizable = {
            slot.get("slotId"): slot.get("isCustomizable")
            for slot in face.iter("ComplicationSlot")
        }
        self.assertEqual(
            customizable,
            {"5": "FALSE", "6": "FALSE", "9": "FALSE", "3": "TRUE", "4": "TRUE", "7": "TRUE", "8": "TRUE"},
        )

    def test_slots_use_only_wff_types_and_render_each(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        seen = 0
        for slot in face.iter("ComplicationSlot"):
            seen += 1
            supported = slot.get("supportedTypes").split()
            self.assertLessEqual(
                set(supported), WFF_TYPES, f"slot {slot.get('slotId')}"
            )
            rendered = {c.get("type") for c in slot.findall("Complication")}
            self.assertEqual(
                set(supported),
                rendered,
                f"slot {slot.get('slotId')} must render every supported type",
            )
        self.assertEqual(seen, 7)

    def test_no_legacy_large_image_type(self):
        text = (WATCHFACE / "res/raw/watchface.xml").read_text()
        self.assertNotIn('type="LARGE_IMAGE"', text)
        self.assertNotIn("LARGE_IMAGE ", text.split("-->", 1)[-1])
        self.assertNotIn("[COMPLICATION.LARGE_IMAGE]", text)

    def test_provider_manifest_uses_legacy_large_image_type(self):
        manifest = parse(ROOT / "Common/src/wear/AndroidManifest.xml")
        for service in manifest.iter("service"):
            for meta in service.iter("meta-data"):
                if meta.get(f"{ANDROID}name") == (
                    "android.support.wearable.complications.SUPPORTED_TYPES"
                ):
                    types = {t.strip() for t in meta.get(f"{ANDROID}value", "").split(",")}
                    self.assertNotIn(
                        "PHOTO_IMAGE", types,
                        f"{service.get(f'{ANDROID}name')} must advertise LARGE_IMAGE, not the WFF name",
                    )

    def test_preset_providers_exist_in_wear_manifest(self):
        providers = wear_providers()
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        for slot in face.iter("ComplicationSlot"):
            policy = slot.find("DefaultProviderPolicy")
            self.assertIsNotNone(policy, f"slot {slot.get('slotId')}")
            component = policy.get("primaryProvider")
            if component is None:
                self.assertIn(
                    policy.get("defaultSystemProvider"),
                    {"WATCH_BATTERY", "STEP_COUNT", "DAY_AND_DATE", "NEXT_EVENT", "EMPTY"},
                    f"slot {slot.get('slotId')}",
                )
                self.assertIn(
                    policy.get("defaultSystemProviderType"),
                    slot.get("supportedTypes").split(),
                )
                continue
            package, _, service = component.partition("/")
            self.assertEqual(package, "tk.glucodata.ng")
            short = "." + service.removeprefix("tk.glucodata.")
            self.assertIn(short, providers, f"provider {service} not in wear manifest")
            provider_type = policy.get("primaryProviderType")
            self.assertIn(provider_type, slot.get("supportedTypes").split())
            self.assertIn(
                provider_type,
                providers[short],
                f"{service} does not offer {provider_type}",
            )

    def test_wellen_dial_uses_wide_multisensor_provider_and_450_bitmap(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        slot = slots_by_id(face)["5"]
        self.assertEqual(
            (slot.get("x"), slot.get("y"), slot.get("width"), slot.get("height")),
            ("0", "0", "450", "450"),
        )
        policy = slot.find("DefaultProviderPolicy")
        self.assertTrue(policy.get("primaryProvider").endswith("BundledFaceValueDataSourceService"))
        self.assertEqual(policy.get("primaryProviderType"), "PHOTO_IMAGE")
        photo = next(c for c in slot.findall("Complication") if c.get("type") == "PHOTO_IMAGE")
        image = photo.find("PartImage")
        self.assertEqual(image.find("Image").get("resource"), "[COMPLICATION.PHOTO_IMAGE]")
        self.assertEqual(image.get("width"), slot.get("width"))
        self.assertEqual(image.get("height"), slot.get("height"))
        provider = (
            ROOT / "Common/src/wear/java/tk/glucodata/glucosecomplication/BundledFaceValueDataSourceService.kt"
        ).read_text()
        self.assertIn("bundledFaceWellenBitmap(values", provider)
        self.assertIn("BUNDLED_FACE_DIAL_SIZE = 450", provider)
        self.assertIn("WELLEN_RING_RADIUS = 180f", provider)
        self.assertIn("WELLEN_ARC_START = 152f", provider)
        self.assertIn("WELLEN_ARC_SWEEP = 236f", provider)
        self.assertIn("Natives::targetlow", provider)
        self.assertIn("Natives::targethigh", provider)

    def test_wellen_ring_marker_and_palettes_follow_the_value(self):
        provider = (
            ROOT / "Common/src/wear/java/tk/glucodata/glucosecomplication/BundledFaceValueDataSourceService.kt"
        ).read_text()
        for needle in (
            "SweepGradient",
            "WELLEN_MARKER_HALF_SWEEP = 3.8f",
            "WELLEN_MARKER_GLOW_WIDTH = 31f",
            "WELLEN_MARKER_CAPSULE_WIDTH = 24f",
            "WELLEN_MARKER_CORE_WIDTH = 12.5f",
            "R.string.in_range",
            "R.string.high_range",
            "R.string.low_range",
            "R.string.watchface_event_label",
            "R.string.watchface_steps_label",
            "MMOL/L",
            "MG/DL",
            "BUNDLED_FACE_TIR_WINDOW_MS",
            "timeInRangePercent",
            "GlucoseFormatter.format(low, isMmol)",
            "GlucoseFormatter.format(high, isMmol)",
            "ComplicationRenderer.drawArrow(canvas, 48f, 48f",
            "R.string.android_auto_minutes_ago",
            "stateText, pillLeft + 23f",
            "val pillCenterY = 104f",
            # Marker, arrow and pill palettes: rose (low and top), mint (in range), amber (high).
            "0xFFFF7A8A",
            "0xFFFF8C9B",
            "0xFFFFB2BC",
            "0xFF4FD18B",
            "0xFF7BE0B8",
            "0xFFAEF7D6",
            "0xFFFFBE80",
            "0xFFFFC489",
            "0xFFFFF4E6",
        ):
            self.assertIn(needle, provider)

    def test_provider_data_expires_with_the_reading(self):
        data = (
            ROOT
            / "Common/src/wear/java/tk/glucodata/glucosecomplication"
            / "GlucoseComplicationData.kt"
        ).read_text()
        self.assertIn("setValidTimeRange", data)
        self.assertIn("TimeRange.before", data)
        self.assertIn("Notify.glucosetimeout", data)
        arrow = (
            ROOT
            / "Common/src/wear/java/tk/glucodata/glucosecomplication"
            / "ArrowValueDataSourceService.kt"
        ).read_text()
        self.assertIn("title = GlucoseComplicationData.readingTimeText", arrow)
        self.assertIn("setValidTimeRange(validRange)", arrow)

    def test_readme_describes_watch_face_push_delivery(self):
        readme = (WATCHFACE / "README.md").read_text()
        self.assertIn("Watch Face Push", readme)
        self.assertIn("assets/default_watchface.apk", readme)
        self.assertNotIn("JugglucoNG-watchface.apk", readme)

    def test_watch_face_push_wiring(self):
        gradle = (ROOT / "Common/build.gradle").read_text()
        self.assertIn("watchfacepush.glucose", (WATCHFACE / "build.sh").read_text())
        self.assertIn("validator-push-cli", gradle)
        self.assertIn("watchface/validator-token.sh", gradle)
        self.assertIn("default_watchface.apk", gradle)
        self.assertIn("TOKEN_XML_OUTPUT", gradle)
        self.assertIn(
            "default_wf_token", (WATCHFACE / "build.sh").read_text()
        )
        self.assertIn("androidx.wear.watchfacepush:watchfacepush", gradle)
        wear_manifest = (ROOT / "Common/src/wear/AndroidManifest.xml").read_text()
        self.assertIn("com.google.wear.permission.PUSH_WATCH_FACES", wear_manifest)
        self.assertIn(
            "com.google.android.wearable.marketplace."
            "DEFAULT_WATCHFACE_VALIDATION_TOKEN",
            wear_manifest,
        )
        self.assertIn("@string/default_wf_token", wear_manifest)
        self.assertIn("BundledWatchFaceReceiver", wear_manifest)
        receiver = (
            ROOT
            / "Common/src/wear/java/tk/glucodata/watchfacepush"
            / "BundledWatchFaceReceiver.kt"
        ).read_text()
        self.assertIn("ACTION_MY_PACKAGE_REPLACED", receiver)
        self.assertIn(".watchfacepush.glucose", receiver)
        manifest = parse(WATCHFACE / "AndroidManifest.xml")
        match = re.search(r"BUNDLED_FACE_VERSION_CODE = (\d+)", receiver)
        self.assertIsNotNone(match)
        self.assertEqual(
            match.group(1), manifest.get(f"{ANDROID}versionCode")
        )

    def test_geometry_stays_on_the_face(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        width, height = int(face.get("width")), int(face.get("height"))

        def check(elem, origin_x=0, origin_y=0):
            x, y = elem.get("x"), elem.get("y")
            w, h = elem.get("width"), elem.get("height")
            if None not in (x, y, w, h):
                self.assertGreaterEqual(origin_x + int(x), 0, elem.tag)
                self.assertGreaterEqual(origin_y + int(y), 0, elem.tag)
                self.assertLessEqual(origin_x + int(x) + int(w), width, elem.tag)
                self.assertLessEqual(origin_y + int(y) + int(h), height, elem.tag)
                origin_x, origin_y = origin_x + int(x), origin_y + int(y)
                if elem.tag == "DigitalClock":
                    origin_x = origin_y = 0
            for child in elem:
                check(child, origin_x, origin_y)

        check(face.find("Scene"))

    def test_every_shipped_locale_has_the_strings(self):
        locales = parse(ROOT / "Common/src/main/res/xml/locales_config.xml")
        names = [loc.get(f"{ANDROID}name") for loc in locales]
        self.assertIn("sk", names)
        expected = None
        for name in names:
            if name == "en":
                directory = "values"
            elif name == "pt-BR":
                directory = "values-pt-rBR"
            else:
                directory = f"values-{name}"
            path = WATCHFACE / "res" / directory / "strings.xml"
            self.assertTrue(path.exists(), f"missing {directory}/strings.xml")
            strings = {
                s.get("name"): (s.text or "").strip()
                for s in parse(path).findall("string")
            }
            self.assertTrue(all(strings.values()), f"empty string in {directory}")
            if expected is None:
                expected = set(strings)
            self.assertEqual(set(strings), expected, directory)

    def test_date_and_weather_use_system_and_wff_sources(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        slots = slots_by_id(face)
        date = slots["6"]
        self.assertEqual((date.get("x"), date.get("y")), ("96", "358"))
        self.assertEqual(date.find("DefaultProviderPolicy").get("defaultSystemProvider"), "DAY_AND_DATE")
        self.assertEqual(date.find("DefaultProviderPolicy").get("defaultSystemProviderType"), "SHORT_TEXT")
        self.assertIn("[COMPLICATION.TITLE]", ET.tostring(date, encoding="unicode"))
        self.assertIn("[COMPLICATION.TEXT]", ET.tostring(date, encoding="unicode"))
        self.assertNotIn("[DAY_OF_WEEK_S]", ET.tostring(face, encoding="unicode"))
        text = (WATCHFACE / "res/raw/watchface.xml").read_text()
        self.assertIn("[CONFIGURATION.showWeather] == \"TRUE\" && [WEATHER.IS_AVAILABLE]", text)
        self.assertIn("[WEATHER.TEMPERATURE]", text)
        self.assertIn("%d°", text)
        weather = next(p for p in face.iter("PartText") if p.get("y") == "191")
        weather_variant = weather.find("Variant")
        self.assertEqual(weather_variant.get("mode"), "AMBIENT")
        self.assertGreater(int(weather_variant.get("value")), 0)
        self.assertLessEqual(int(weather_variant.get("value")), 255)

    def test_calendar_slot_uses_next_event_and_stays_clean(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        slot = slots_by_id(face)["9"]
        self.assertEqual(slot.get("isCustomizable"), "FALSE")
        self.assertEqual(slot.get("supportedTypes"), "SHORT_TEXT EMPTY")
        policy = slot.find("DefaultProviderPolicy")
        self.assertEqual(policy.get("defaultSystemProvider"), "NEXT_EVENT")
        self.assertEqual(policy.get("defaultSystemProviderType"), "SHORT_TEXT")
        x, y, w, h = (int(slot.get(k)) for k in ("x", "y", "width", "height"))
        self.assertTrue(inside_bezel(x, y, w, h, margin=2))
        self.assertGreater(y, 320)
        self.assertLess(y, 360)
        self.assertGreater(int(slot.find("Variant").get("value")), 0)
        text = slot.find("Complication[@type='SHORT_TEXT']/PartText/Text")
        self.assertEqual(text.get("align"), "CENTER")
        self.assertEqual(text.get("ellipsis"), "TRUE")
        self.assertIn("[COMPLICATION.TEXT]", ET.tostring(text, encoding="unicode"))
        # The calendar line must not invent an event when the system has none.
        self.assertEqual(len(slot.findall("Complication[@type='EMPTY']")), 1)

    def test_battery_and_steps_slots_sit_in_disc_and_tile(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        slots = slots_by_id(face)
        self.assertEqual(slots["3"].find("DefaultProviderPolicy").get("defaultSystemProvider"), "WATCH_BATTERY")
        self.assertEqual(slots["4"].find("DefaultProviderPolicy").get("defaultSystemProvider"), "STEP_COUNT")
        for slot_id in ("3", "4"):
            slot = slots[slot_id]
            self.assertEqual(slot.get("isCustomizable"), "TRUE")
            self.assertEqual(slot.get("supportedTypes"), "SHORT_TEXT EMPTY")
            x, y, w, h = (int(slot.get(k)) for k in ("x", "y", "width", "height"))
            self.assertTrue(inside_bezel(x, y, w, h, margin=2), slot_id)
            self.assertGreater(int(slot.find("Variant").get("value")), 0)
            template = slot.find("Complication[@type='SHORT_TEXT']/PartText/Text/Font/Template")
            self.assertEqual(template.text, "%s")
            self.assertEqual(template.find("Parameter").get("expression"), "[COMPLICATION.TEXT]")
        battery = slots["3"]
        self.assertTrue(180 <= int(battery.get("y")) <= 200)
        self.assertEqual(int(battery.get("x")) + int(battery.get("width")) // 2, 97)
        steps = slots["4"]
        self.assertTrue(370 <= int(steps.get("y")) <= 390)
        self.assertEqual(int(steps.get("x")) + int(steps.get("width")) // 2, 293)

    def test_top_line_holds_iob_and_cob_values(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        slots = slots_by_id(face)
        for slot_id, provider in (("7", "JournalIobDataSourceService"), ("8", "JournalCobDataSourceService")):
            slot = slots[slot_id]
            policy = slot.find("DefaultProviderPolicy")
            self.assertTrue(policy.get("primaryProvider").endswith(provider))
            self.assertEqual(policy.get("primaryProviderType"), "SHORT_TEXT")
            self.assertEqual(slot.get("isCustomizable"), "TRUE")
            self.assertEqual(slot.get("supportedTypes"), "SHORT_TEXT EMPTY")
            x, y, w, h = (int(slot.get(k)) for k in ("x", "y", "width", "height"))
            self.assertTrue(inside_bezel(x, y, w, h, margin=2), slot_id)
            self.assertLess(y + h, 90)
            self.assertGreater(int(slot.find("Variant").get("value")), 0)
            template = slot.find("Complication[@type='SHORT_TEXT']/PartText/Text/Font/Template")
            self.assertEqual(template.text, "%s")
            self.assertEqual(template.find("Parameter").get("expression"), "[COMPLICATION.TEXT]")
        group = next(g for g in face.iter("Group") if g.get("name") == "iobCobLine")
        self.assertGreater(int(group.find("Variant").get("value")), 0)
        xml_group = ET.tostring(group, encoding="unicode")
        self.assertIn("#ff8fc7ff", xml_group)  # IOB blue label
        self.assertIn("#ffffb774", xml_group)  # COB amber label
        labels = [f.text for f in group.iter("Font")]
        self.assertEqual(labels, ["IOB", "·", "COB"])

    def test_slot_bounds_keep_dial_full_face_and_other_slots_disjoint(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        slots = list(face.iter("ComplicationSlot"))
        rect = lambda s: tuple(int(s.get(k)) for k in ("x", "y", "width", "height"))
        def bounding(s):
            x, y, _, _ = rect(s)
            a, b, w, h = rect(s.find("BoundingBox"))
            return x + a, y + b, w, h

        def disjoint(first, second):
            x, y, w, h = first
            a, b, c, d = second
            return x + w <= a or a + c <= x or y + h <= b or b + d <= y

        # WFF crops slot content to the bounding area ("Any content outside of
        # the bounding area is cropped"). The Wellen dial is a 450 px photo
        # image, so slot 5 must keep the whole face inside its bounding box:
        # build 125 had a small tap box (130, 88, 270 x 232) and the watch cut
        # the dial to a centre rectangle, losing ring, discs, tile and marker.
        dial = slots_by_id(face)["5"]
        self.assertEqual(rect(dial), (0, 0, 450, 450))
        self.assertEqual(rect(dial.find("BoundingBox")), (0, 0, 450, 450))
        for slot in slots:
            x, y, w, h = rect(slot)
            a, b, c, d = rect(slot.find("BoundingBox"))
            self.assertTrue(a >= 0 and b >= 0 and a + c <= w and b + d <= h,
                f"slot {slot.get('slotId')} bounding area must stay inside its slot")

        # The dial covers the whole face and its tap area therefore overlaps the
        # other slots. Every other pair stays apart, visually and for taps.
        others = [s for s in slots if s.get("slotId") != "5"]
        for slot in others:
            self.assertTrue(inside_bezel(*rect(slot), margin=2), slot.get("slotId"))
        for i, first in enumerate(others):
            for second in others[i + 1:]:
                pair = {first.get("slotId"), second.get("slotId")}
                self.assertTrue(disjoint(bounding(first), bounding(second)),
                    f"slot tap areas {pair} must not overlap")
                self.assertTrue(disjoint(rect(first), rect(second)),
                    f"visual slot boxes {pair} must not overlap")

    def test_typography_is_static_ibm_plex_sans(self):
        for name in ("ibm_plex_sans_light", "ibm_plex_sans_bold"):
            font = WATCHFACE / "res" / "font" / f"{name}.ttf"
            self.assertTrue(font.exists(), f"missing {font}")
            self.assertNotIn(b"fvar", font.read_bytes()[:4096], name)
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        families = {f.get("family") for f in face.iter("Font")}
        self.assertEqual(
            families, {"ibm_plex_sans_light", "ibm_plex_sans_bold"}
        )
        clock = next(face.iter("TimeText")).find("Font")
        self.assertEqual(clock.get("family"), "ibm_plex_sans_light")
        self.assertEqual(clock.get("size"), "42")
        for clock in face.iter("TimeText"):
            self.assertEqual(clock.get("hourFormat"), "SYNC_TO_DEVICE")
        header = (ROOT / "Common/src/wear/java/tk/glucodata/glucosecomplication/BundledFaceValueDataSourceService.kt").read_text()
        self.assertIn("R.font.ibm_plex_sans_var", header)
        self.assertIn("bundledFaceTypeface(plex, 700)", header)
        self.assertIn("bundledFaceTypeface(plex, 300)", header)
        self.assertIn("bundledFaceTypeface(plex, 600)", header)
        self.assertIn("Build.VERSION.SDK_INT >= Build.VERSION_CODES.P", header)

    def test_ambient_dims_the_face_without_animations(self):
        face = parse(WATCHFACE / "res/raw/watchface.xml")
        scene = face.find("Scene")
        background = scene.find("Variant")
        self.assertEqual(background.get("mode"), "AMBIENT")
        self.assertEqual(background.get("target"), "backgroundColor")
        self.assertEqual(background.get("value"), "#ff000000")

        slot = slots_by_id(face)["5"]
        photo = next(c for c in slot.findall("Complication") if c.get("type") == "PHOTO_IMAGE")
        variant = photo.find("PartImage/Variant")
        self.assertEqual(variant.get("mode"), "AMBIENT")
        self.assertLess(int(variant.get("value")), 255)
        self.assertGreater(int(variant.get("value")), 0)
        clocks = list(face.iter("DigitalClock"))
        active = [c for c in clocks if c.get("alpha") != "0"]
        ambient = [c for c in clocks if c.get("alpha") == "0"]
        self.assertEqual(len(active), 1)
        self.assertEqual(len(ambient), 1)
        self.assertEqual(active[0].find("Variant").get("mode"), "AMBIENT")
        self.assertEqual(active[0].find("Variant").get("value"), "0")
        clock_variant = ambient[0].find("Variant")
        self.assertEqual(clock_variant.get("mode"), "AMBIENT")
        self.assertLess(int(clock_variant.get("value")), 255)
        self.assertGreater(int(clock_variant.get("value")), 0)

        for slot_id in ("6", "7", "8", "9", "3", "4"):
            ambient_variant = slots_by_id(face)[slot_id].find("Variant")
            self.assertEqual(ambient_variant.get("mode"), "AMBIENT", slot_id)
            self.assertGreater(int(ambient_variant.get("value")), 0, slot_id)
            self.assertLessEqual(int(ambient_variant.get("value")), 255, slot_id)

        line = next(g for g in face.iter("Group") if g.get("name") == "iobCobLine")
        self.assertEqual(line.find("Variant").get("mode"), "AMBIENT")
        self.assertGreater(int(line.find("Variant").get("value")), 0)
        self.assertEqual(
            [g for g in face.iter("Group") if g.get("name") in ("haloBackdrop", "ambientRing", "haloRings")],
            [],
        )
        self.assertEqual(list(face.iter("PartAnimatedImage")), [])
        self.assertEqual(list(face.iter("AnimationController")), [])
        self.assertEqual(list(face.iter("SecondHand")), [])
        for ambient_variant in face.iter("Variant"):
            self.assertEqual(ambient_variant.get("duration"), "0.0", ambient_variant.attrib)

    def test_cached_reading_caption_and_arrow_do_not_freeze_relative_age(self):
        data = (
            ROOT
            / "Common/src/wear/java/tk/glucodata/glucosecomplication"
            / "GlucoseComplicationData.kt"
        ).read_text()
        self.assertNotIn("reading_minutes_ago", data)
        self.assertNotIn("readingAgeMillis", data)
        self.assertIn("format(java.util.Date(at))", data)
        self.assertIn("TimeRange.before(Instant.ofEpochMilli(reading.timeMillis + Notify.glucosetimeout))", data)
        arrow = (
            ROOT
            / "Common/src/wear/java/tk/glucodata/glucosecomplication"
            / "ArrowValueDataSourceService.kt"
        ).read_text()
        self.assertNotIn("readingAgeMillis", arrow)
        self.assertIn("arrowBitmap(ICON_PX, reading.rate, ComplicationRenderer.ICON_TINT)", arrow)

    def test_build_script_agrees_with_manifest_and_gradle(self):
        manifest = parse(WATCHFACE / "AndroidManifest.xml")
        script = (WATCHFACE / "build.sh").read_text()

        def script_value(flag):
            match = re.search(rf"--{flag} (\S+)", script)
            self.assertIsNotNone(match, flag)
            return match.group(1)

        self.assertEqual(
            script_value("version-code"), manifest.get(f"{ANDROID}versionCode")
        )
        self.assertEqual(
            script_value("version-name"), manifest.get(f"{ANDROID}versionName")
        )
        sdk = manifest.find("uses-sdk")
        self.assertEqual(
            script_value("min-sdk-version"), sdk.get(f"{ANDROID}minSdkVersion")
        )
        self.assertEqual(
            script_value("target-sdk-version"),
            sdk.get(f"{ANDROID}targetSdkVersion"),
        )
        gradle = (ROOT / "Common/build.gradle").read_text()
        target = re.search(r"TARGETSDK\s*=\s*(\d+)", gradle).group(1)
        self.assertEqual(sdk.get(f"{ANDROID}targetSdkVersion"), target)


if __name__ == "__main__":
    unittest.main()
