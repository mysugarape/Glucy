import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def read(path):
    return (ROOT / path).read_text()


class QuickAddTileLibraryTests(unittest.TestCase):
    def test_config_carries_the_insulin_library_id(self):
        config = read("Common/src/wear/java/tk/glucodata/tile/QuickAddTileConfig.kt")
        self.assertIn("val presetId: Long = 0L", config)
        self.assertIn("presetId = if (value.isInsulin) value.presetId else 0L", config)
        self.assertIn("internal fun encodeValues", config)
        self.assertIn("internal fun decodeValues", config)
        self.assertIn("presetId = presetId.takeIf", config)

    def test_editor_uses_the_phone_libraries(self):
        screen = read("Common/src/wear/java/tk/glucodata/ui/screens/QuickTileSettingsScreen.kt")
        self.assertIn("WearJournalSync.requestSync()", screen)
        self.assertIn("WearJournalSync.journal.collectAsState()", screen)
        self.assertIn("journal.presets", screen)
        self.assertIn("journal.foods", screen)
        self.assertIn("food.carbsGrams", screen)
        self.assertIn("food.referenceGrams", screen)
        self.assertIn("QuickAddTileConfig.add(context, name, amount, type, presetId)", screen)
        self.assertIn("quick_tile_no_insulin_library", screen)
        self.assertIn("quick_tile_no_food_library", screen)
        self.assertIn("quick_tile_manual_name", screen)

    def test_tile_renderer_uses_the_shared_wellen_design(self):
        bitmap = read("Common/src/wear/java/tk/glucodata/tile/WellenQuickTileBitmap.kt")
        service = read("Common/src/wear/java/tk/glucodata/tile/QuickTileService.kt")
        for needle in (
            "WellenDesign.FIELD_TOP", "WellenDesign.FIELD_MID", "WellenDesign.FIELD_DEEP",
            "WellenDesign.CHROME", "WellenDesign.HIGH", "WellenDesign.GLASS_TOP",
            "WellenDesign.GLASS_BOTTOM", "WellenDesign.PILL_SURFACE", "WellenDesign.IN_RANGE",
            "WellenDesign.DIM", "bundledFaceTypeface", "BlurMaskFilter",
            "QuickTileFrame.header()", "QuickTileFrame.cellRows(values.size, variant)",
            "QuickAddTileConfig.formatValue(value)", "QuickTileVariant.STRUCTURE",
            "QuickTileVariant.COMPACT", "QuickTileVariant.DEPTH",
            "drawStructureCell(", "drawCompactCell(", "drawDepthCell(",
            "drawGlassRect(", "drawMarkerCapsule(",
        ):
            self.assertIn(needle, bitmap)
        # Gliederung stands without strokes below the capsules.
        self.assertNotIn("drawRowShelf", bitmap)
        self.assertNotIn("Engraved divider", bitmap)
        self.assertNotIn("bandBottom + 1.4f", bitmap)
        # Readable text per variant: large values and clear labels.
        self.assertIn("textSize = 16.4f * s", bitmap)
        self.assertIn("val labelBase = if (rows <= 2) 19f else 16.5f", bitmap)
        self.assertIn("val numberBase = if (rows <= 2) 58f else 42f", bitmap)
        self.assertIn("textSize = numberBase * 0.52f * s", bitmap)
        self.assertIn("textSize = (if (rows <= 2) 64f else 46f) * s", bitmap)
        self.assertIn("textSize = 15.5f * s", bitmap)
        self.assertIn("letterSpacing = 0.03f", bitmap)
        self.assertIn("textSize = (if (rows <= 2) 58f else 42f) * s", bitmap)
        self.assertIn("textScaleX = 0.90f", bitmap)
        self.assertIn("activeIndex: Int = -1", bitmap)
        self.assertIn("drawMarkerCapsule(", bitmap)
        self.assertIn("wellenQuickTileBitmap(", service)
        self.assertIn("variant = variant", service)
        self.assertIn("activeIndex = activeIndex", service)
        self.assertIn("QuickAddTileConfig.activeIndex(app)", service)
        self.assertIn("QuickTileFrame.header()", service)
        self.assertIn("QuickTileFrame.hitRows(frame.count, frame.variant)", service)
        self.assertIn("QuickAddActivity.SLOT_ENTRY", service)
        self.assertNotIn("QuickTileFrame.cells(frame.count)", service)
        for old in ("Halo glass cell", "Halo divider", "INSULIN_COLOR", "CARBS_COLOR", "drawBackdrop"):
            self.assertNotIn(old, service)
            self.assertNotIn(old, bitmap)

    def test_three_switchable_etagen_variants_share_the_frame_geometry(self):
        frame = read("Common/src/wear/java/tk/glucodata/tile/QuickTileFrame.kt")
        for needle in (
            "enum class QuickTileVariant", 'STRUCTURE("gliederung")', 'COMPACT("kompakt")',
            'DEPTH("tiefe")', "var variant: QuickTileVariant",
            "fun cells(count: Int, variant: QuickTileVariant = this.variant)",
            "fun hits(count: Int, variant: QuickTileVariant = this.variant)",
            "fun cellRows(count: Int, variant: QuickTileVariant = this.variant)",
            "fun hitRows(count: Int, variant: QuickTileVariant = this.variant)",
            "fun etagenCells(n: Int, compact: Boolean)", "COMPACT_SAFE_RADIUS",
            "fun fitWidth(", "fun groupRows(", "fun expand(",
        ):
            self.assertIn(needle, frame)
        self.assertNotIn("buttonCells", frame)
        self.assertNotIn("listCells", frame)
        self.assertIn("QuickTileVariant.STRUCTURE", frame)
        self.assertIn("QuickTileVariant.COMPACT", frame)
        self.assertIn("var variant: QuickTileVariant = QuickTileVariant.STRUCTURE", frame)
        service = read("Common/src/wear/java/tk/glucodata/tile/QuickTileService.kt")
        self.assertIn("val variant: QuickTileVariant = QuickTileFrame.variant", service)
        self.assertIn("val variant = QuickTileFrame.variant", service)
        self.assertIn("QuickTileFrame.hitRows(frame.count, frame.variant)", service)
        self.assertIn('.setId("quick$index")', service)
        self.assertIn("QuickAddActivity.EXTRA_SLOT to", service)

    def test_active_capsule_remembers_the_last_logged_value(self):
        config = read("Common/src/wear/java/tk/glucodata/tile/QuickAddTileConfig.kt")
        for needle in (
            'private const val KEY_ACTIVE = "active"', "fun markActive(context: Context?, id: String)",
            "fun activeIndex(context: Context? = Applic.app): Int",
            "internal fun activeIndexIn(items: List<QuickTileValue>, id: String?): Int",
            ".remove(KEY_ACTIVE)", "QuickTileService.update()",
        ):
            self.assertIn(needle, config)
        activity = read("Common/src/wear/java/tk/glucodata/tile/QuickAddActivity.kt")
        self.assertIn("QuickAddTileConfig.markActive(this, value.id)", activity)
        self.assertLess(activity.index("QuickAddTileConfig.createEntry(value)"),
                        activity.index("QuickAddTileConfig.markActive(this, value.id)"))

    def test_header_opens_manual_entry_and_cells_log_with_one_tap(self):
        activity = read("Common/src/wear/java/tk/glucodata/tile/QuickAddActivity.kt")
        self.assertIn("SLOT_ENTRY = -2", activity)
        self.assertIn("PendingNavigation.EXTRA_ROUTE", activity)
        self.assertIn("WearRoutes.QUICK_ADD", activity)
        self.assertIn("QuickAddTileConfig.createEntry(value)", activity)
        frame = read("Common/src/wear/java/tk/glucodata/tile/QuickTileFrame.kt")
        self.assertIn("fun header(): Cell", frame)
        self.assertIn("HEADER_LEFT", frame)
        app = read("Common/src/wear/java/tk/glucodata/ui/WearApp.kt")
        self.assertIn("WearRoutes.QUICK_ADD -> WearRoutes.QUICK_ADD", app)
        self.assertIn("composable(WearRoutes.QUICK_ADD)", app)
        self.assertIn("composable(WearRoutes.QUICK_TILE)", app)
        self.assertIn("QuickAddEntryScreen", app)

    def test_manual_entry_uses_the_crown_and_journal_outbox(self):
        screen = read("Common/src/wear/java/tk/glucodata/ui/screens/QuickAddEntryScreen.kt")
        for needle in (
            "onRotaryScrollEvent", "rotaryAccum", "focusRequester", "focusable()",
            "QuickAddEntry.adjust", "QuickAddEntry.start", "QuickAddEntry.createEntry",
            "journal.presets", "WearJournalSync.requestSync()",
            "WearJournalSync.TYPE_INSULIN", "WearJournalSync.TYPE_CARBS",
            "LocalWearBackAction", "BackHandler", "R.string.save",
        ):
            self.assertIn(needle, screen)
        helper = read("Common/src/wear/java/tk/glucodata/tile/QuickAddEntry.kt")
        for needle in (
            "INSULIN_STEP = 0.5f", "CARBS_STEP = 5f",
            "INSULIN_MIN = 0.5f", "CARBS_MIN = 5f",
            "INSULIN_MAX = 30f", "CARBS_MAX = 200f",
            "fun adjust(", "WearJournalSync.sendAdd(",
            "presetId = if (type == WearJournalSync.TYPE_INSULIN) presetId else 0L",
        ):
            self.assertIn(needle, helper)
    def test_strings_exist_in_english_and_german(self):
        keys = (
            "quick_tile_choose_insulin", "quick_tile_choose_food",
            "quick_tile_insulin_from_library", "quick_tile_food_from_library",
            "quick_tile_no_insulin_library", "quick_tile_no_food_library",
            "quick_tile_manual_name", "quick_tile_library_pick",
            "quick_add_title", "quick_add_hint", "quick_add_insulin_section",
            "quick_add_carbs_section", "quick_add_insulin_generic",
            "quick_add_carbs_hint", "quick_add_crown_hint",
        )
        english = read("Common/src/wear/res/values/strings.xml")
        german = read("Common/src/wear/res/values-de/strings.xml")
        for key in keys:
            self.assertIn(f'<string name="{key}">', english, key)
            self.assertIn(f'<string name="{key}">', german, key)

    def test_quick_tile_doku_is_bilingual(self):
        path = ROOT / "docs/wear-quick-add-tile.md"
        self.assertTrue(path.exists(), path)
        doc = path.read_text()
        for needle in (
            "## Deutsch", "## English", "Insulinbibliothek", "Lebensmittelbibliothek",
            "WearJournalSync", "presetId", "QuickTileService", "WellenDesign",
            "QuickTileSettingsScreen", "QuickAddActivity", "NaN",
            "Etagen", "Gliederung", "Kompakt", "Tiefe", "QuickTileVariant",
            "Trefferfläche", "aktive Kapsel", "Vorschau", "Preview",
            "ohne Linien",
            "glucy-schnellwahl-kachel-lklwym-preview.freebuff.site",
            "QuickAddEntryScreen", "SLOT_ENTRY", "Krone", "crown",
        ):
            self.assertIn(needle, doc)


if __name__ == "__main__":
    unittest.main()
