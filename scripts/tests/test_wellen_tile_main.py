import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class WellenTileMainTests(unittest.TestCase):
    def test_wellen_tile_and_main_screen_reuse_the_ring_design(self):
        design = (
            ROOT / "Common/src/wear/java/tk/glucodata/glucosecomplication/WellenDesign.kt"
        ).read_text()
        for needle in (
            "val ringStops", "CENTER_X = 225f", "CENTER_Y = 212f", "RING_RADIUS = 180f",
            "ARC_START = 152f", "ARC_SWEEP = 236f", "MARKER_HALF_SWEEP = 3.8f",
            "MARKER_CAPSULE_WIDTH = 24f", "fun angle(", "fun traceStops()",
        ):
            self.assertIn(needle, design)
        face = (
            ROOT / "Common/src/wear/java/tk/glucodata/glucosecomplication/BundledFaceValueDataSourceService.kt"
        ).read_text()
        self.assertIn("private val WELLEN_RING_STOPS = WellenDesign.ringStops", face)
        self.assertIn("wellenPaletteFor(reading != null, value, low, high)", face)

    def test_wellen_tile_draws_ring_marker_glass_and_wave_chart_without_widgets(self):
        tile = (
            ROOT / "Common/src/wear/java/tk/glucodata/tile/WellenTileBitmap.kt"
        ).read_text()
        service = (
            ROOT / "Common/src/wear/java/tk/glucodata/tile/GlucoseTileService.kt"
        ).read_text()
        for needle in (
            "WellenDesign.ringStops", "SweepGradient", "wellenPaletteFor",
            "MARKER_HALF_SWEEP", "MARKER_CAPSULE_WIDTH", "Fuge on glass",
            "drawWellenChart", "monotonePath", "DashPathEffect", "traceShader",
            "WellenDesign.traceStops()", "WELLEN_TILE_RANGE_HOURS = 3",
            "bundledFaceTypeface", "rangePaint",
        ):
            self.assertIn(needle, tile)
        for forbidden in (
            "watchface_event_label", "watchface_steps_label", "NEXT_EVENT",
            "WATCH_WEATHER", "WEATHER", "TEMPERATURE",
        ):
            self.assertNotIn(forbidden, tile)
            self.assertNotIn(forbidden, service)
        # The value tile repeats no face widgets: no battery or time-in-range discs.
        for face_widget in (
            "batteryPercent", "timeInRangePercent", "bundledFaceBatteryPercent",
            "BundledFaceTimeInRange", "drawDisc", "isMmol",
        ):
            self.assertNotIn(face_widget, tile)
        self.assertNotIn("batteryPercent", service)
        self.assertNotIn("timeInRangePercent", service)
        self.assertNotIn("bundledFaceBatteryPercent", service)
        self.assertNotIn("BundledFaceTimeInRange", service)
        self.assertIn("wellenTileBitmap(", service)
        self.assertIn("NotificationHistorySource.getDisplayHistory", service)
        self.assertNotIn("WearTileStyle", service)
        settings = (
            ROOT / "Common/src/wear/java/tk/glucodata/ui/screens/SettingsScreen.kt"
        ).read_text()
        self.assertNotIn("WearTileStyle", settings)

    def test_wellen_main_screen_uses_the_shared_design_and_chart_palette(self):
        main = (
            ROOT / "Common/src/wear/java/tk/glucodata/ui/screens/MainScreen.kt"
        ).read_text()
        chart = (
            ROOT / "Common/src/wear/java/tk/glucodata/ui/screens/ChartScreen.kt"
        ).read_text()
        colors = (
            ROOT / "Common/src/wear/java/tk/glucodata/ui/WearGlucoseColors.kt"
        ).read_text()
        draw = (
            ROOT / "Common/src/wear/java/tk/glucodata/ui/screens/WearChart.kt"
        ).read_text()
        for needle in (
            "fun WellenHeroDial(", "wellenPaletteFor(", "WellenDesign.angle(",
            "wellenSweepStops()", "wellen = true", "WellenDesign.FIELD",
        ):
            self.assertIn(needle, main)
        self.assertNotIn("fun HudHeroDial(", main)
        self.assertIn("wellen: Boolean = false", chart)
        self.assertIn("wellenTracePalette()", chart)
        self.assertIn("fun wellenTracePalette()", colors)
        self.assertIn("internal fun WearChart(", draw)
        self.assertIn("detectChartTransforms", draw)

    def test_wear_wellen_tile_and_main_doku_is_bilingual(self):
        for path in (
            ROOT / "docs/wear-wellen-tile-main.md",
            ROOT / "docs/wear-main-screen-hud.md",
        ):
            self.assertTrue(path.exists(), path)
        doc = (ROOT / "docs/wear-wellen-tile-main.md").read_text()
        self.assertIn("## Deutsch", doc)
        self.assertIn("## English", doc)
        self.assertIn("GlucoseTileService", doc)
        self.assertIn("Verlaufsskala", doc)
        self.assertNotIn("Akku mit Füllstand", doc)
        self.assertIn("Zielbereich", doc)
        self.assertIn("target range", doc)


if __name__ == "__main__":
    unittest.main()
