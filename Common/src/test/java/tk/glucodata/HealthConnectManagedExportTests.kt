package tk.glucodata

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Managed drivers publish through processExternalCurrentReading, which has no callback of
 * its own, and a watch-owned sensor reaches the phone only through WearSync2's exchange
 * hook (pushToPeer false). Both paths must trigger the Health Connect export as well, or
 * the export switch does nothing for them. Source checks, like
 * HealthConnectNullSensorptrTests: the natives live in libg.so.
 */
class HealthConnectManagedExportTests {
    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "Common/src/main/cpp/g.cpp").isFile) return dir
            dir = dir.parentFile
        }
        throw AssertionError("repo root not found")
    }

    private fun flattened(relative: String): String =
        File(repoRoot(), relative).readText().replace(Regex("\\s+"), " ")

    @Test
    fun externalCurrentReadingTriggersTheHealthConnectExport() {
        val callback = flattened("Common/src/main/java/tk/glucodata/SuperGattCallback.java")
        val publish = callback.substring(callback.indexOf("static void processExternalCurrentReading("))
            .substringBefore("private static float stockPrimaryValue(")
        val afterPublish = publish.substringAfter("dowithglucose(resolvedSensorSerial")
        assertTrue(
            "processExternalCurrentReading must trigger the Health Connect export after publishing",
            afterPublish.contains("exportExternalReadingToHealthConnect(resolvedSensorSerial)"),
        )
    }

    @Test
    fun theManagedHelperExportsOnlyWhenTheSwitchIsOnAndUsesAResolvedRecord() {
        val callback = flattened("Common/src/main/java/tk/glucodata/SuperGattCallback.java")
        val helper = callback.substring(callback.indexOf("private static void exportExternalReadingToHealthConnect("))
            .substringBefore("private static boolean exportsAsMainSensor(")
        assertTrue(helper.contains("!Natives.gethealthConnect()"))
        assertTrue(helper.contains("cb.exportToHealthConnect()"))
        assertTrue("the fallback must resolve the native record by sensor name", helper.contains("resolveSensorPtrByName(sensorSerial)"))
        assertTrue(helper.contains("HealthConnectAccess.writeAllDirect(sensorptr, sensorSerial)"))
    }

    @Test
    fun completeManagedLiveReadingDoesNotQueueTheExportASecondTime() {
        val callback = flattened("Common/src/main/java/tk/glucodata/SuperGattCallback.java")
        val complete = callback.substring(callback.indexOf("protected final void completeManagedLiveReading("))
            .substringBefore("protected void handleGlucoseResult(")
        assertFalse(
            "processExternalCurrentReading already exports, so completing the live path must not export again",
            complete.contains("exportToHealthConnect()"),
        )
    }

    @Test
    fun watchSyncedReadingsTriggerTheHealthConnectExport() {
        val callback = flattened("Common/src/main/java/tk/glucodata/SuperGattCallback.java")
        val exchange = callback.substring(callback.indexOf("static void emitExchangeOutputs("))
            .substringBefore("if (exchangeOutputDecision.getSendWearInt())")
        assertTrue(
            "a reading mirrored from the watch (pushToPeer false) must trigger the export",
            exchange.contains("if (!pushToPeer) exportExternalReadingToHealthConnect(SerialNumber)"),
        )
    }
}
