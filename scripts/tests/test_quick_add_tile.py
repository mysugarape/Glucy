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
            "bundledFaceTypeface", "BlurMaskFilter", "QuickTileFrame.header()",
            "QuickTileFrame.cells(values.size, variant)",
            "QuickAddTileConfig.formatValue(value)", "QuickTileVariant.STACKS",
            "QuickTileVariant.BUTTONS", "QuickTileVariant.LIST",
            "drawStackCell(", "drawButtonCell(", "drawListRow(",
        ):
            self.assertIn(needle, bitmap)
        # Tile text is readable at watch size: header, label and value are large.
        self.assertIn("textSize = 16.4f * s", bitmap)
        self.assertIn("val labelBase = if (rows <= 2) 19f else 17f", bitmap)
        self.assertIn("textSize = (if (rows <= 2) 56f else 40f) * s", bitmap)
        self.assertIn("textSize = diameter * 0.165f", bitmap)
        self.assertIn("textSize = diameter * 0.33f", bitmap)
        self.assertIn("(rowHeight * 0.36f).coerceIn(15f * s, 20f * s)", bitmap)
        self.assertIn("(rowHeight * 0.62f).coerceIn(26f * s, 40f * s)", bitmap)
        self.assertIn("textScaleX = 0.90f", bitmap)
        self.assertIn("wellenQuickTileBitmap(", service)
        self.assertIn("variant = variant", service)
        self.assertIn("QuickTileFrame.header()", service)
        self.assertIn("QuickTileFrame.hitRows(frame.count, frame.variant)", service)
        self.assertIn("QuickAddActivity.SLOT_EDITOR", service)
        self.assertNotIn("QuickTileFrame.cells(frame.count)", service)
        for old in ("Halo glass cell", "Halo divider", "INSULIN_COLOR", "CARBS_COLOR", "drawBackdrop"):
            self.assertNotIn(old, service)
            self.assertNotIn(old, bitmap)

    def test_three_switchable_layout_variants_share_the_frame_geometry(self):
        frame = read("Common/src/wear/java/tk/glucodata/tile/QuickTileFrame.kt")
        for needle in (
            "enum class QuickTileVariant", 'STACKS("etagen")', 'BUTTONS("knoepfe")',
            'LIST("zeilen")', "var variant: QuickTileVariant",
            "fun cells(count: Int, variant: QuickTileVariant = this.variant)",
            "fun hits(count: Int, variant: QuickTileVariant = this.variant)",
            "fun hitRows(count: Int, variant: QuickTileVariant = this.variant)",
            "fun fitWidth(", "SAFE_RADIUS", "fun stackCells(", "fun buttonCells(",
            "fun listCells(", "fun expand(",
        ):
            self.assertIn(needle, frame)
        service = read("Common/src/wear/java/tk/glucodata/tile/QuickTileService.kt")
        self.assertIn("val variant: QuickTileVariant = QuickTileFrame.variant", service)
        self.assertIn("val variant = QuickTileFrame.variant", service)
        self.assertIn("QuickTileFrame.hitRows(frame.count, frame.variant)", service)
        self.assertIn('.setId("quick$index")', service)
        self.assertIn("QuickAddActivity.EXTRA_SLOT to", service)

    def test_header_opens_the_editor_and_cells_log_with_one_tap(self):
        activity = read("Common/src/wear/java/tk/glucodata/tile/QuickAddActivity.kt")
        self.assertIn("SLOT_EDITOR = -2", activity)
        self.assertIn("PendingNavigation.EXTRA_ROUTE", activity)
        self.assertIn("WearRoutes.QUICK_TILE", activity)
        self.assertIn("QuickAddTileConfig.createEntry(value)", activity)
        app = read("Common/src/wear/java/tk/glucodata/ui/WearApp.kt")
        self.assertIn("WearRoutes.QUICK_TILE -> WearRoutes.QUICK_TILE", app)
        self.assertIn("composable(WearRoutes.QUICK_TILE)", app)
        frame = read("Common/src/wear/java/tk/glucodata/tile/QuickTileFrame.kt")
        self.assertIn("fun header(): Cell", frame)
        self.assertIn("HEADER_LEFT", frame)

    def test_strings_exist_in_english_and_german(self):
        keys = (
            "quick_tile_choose_insulin", "quick_tile_choose_food",
            "quick_tile_insulin_from_library", "quick_tile_food_from_library",
            "quick_tile_no_insulin_library", "quick_tile_no_food_library",
            "quick_tile_manual_name", "quick_tile_library_pick",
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
            "Etagen", "Knöpfe", "Zeilen", "QuickTileVariant", "Trefferfläche",
            "Vorschau", "Preview", "glucy-schnellwahl-kachel-lklwym-preview.freebuff.site",
        ):
            self.assertIn(needle, doc)


if __name__ == "__main__":
    unittest.main()
