package tk.glucodata

import android.app.NotificationManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sleep silence is a per-device option. It only suppresses an alarm when it is
 * enabled and the device is in Do Not Disturb or a sleep mode that drives the
 * interruption filter.
 */
class SleepSilencePolicyTests {

    @Test
    fun optionOffNeverBlocksAnAlarm() {
        assertFalse(AlertDeliveryPolicy.sleepSilenceBlocksAlarm(false, false))
        assertFalse(AlertDeliveryPolicy.sleepSilenceBlocksAlarm(false, true))
    }

    @Test
    fun optionOnBlocksOnlyWhileDoNotDisturbOrSleepModeIsActive() {
        assertFalse(AlertDeliveryPolicy.sleepSilenceBlocksAlarm(true, false))
        assertTrue(AlertDeliveryPolicy.sleepSilenceBlocksAlarm(true, true))
    }

    @Test
    fun everyDoNotDisturbFilterBlocksWhenTheOptionIsOn() {
        val dndFilters = listOf(
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            NotificationManager.INTERRUPTION_FILTER_NONE,
            NotificationManager.INTERRUPTION_FILTER_ALARMS,
        )
        dndFilters.forEach { filter ->
            assertTrue(AlertDeliveryPolicy.isDoNotDisturbActive(filter))
            assertTrue(AlertDeliveryPolicy.sleepSilenceBlocksAlarm(true, AlertDeliveryPolicy.isDoNotDisturbActive(filter)))
        }
        assertFalse(AlertDeliveryPolicy.isDoNotDisturbActive(NotificationManager.INTERRUPTION_FILTER_ALL))
        assertFalse(AlertDeliveryPolicy.isDoNotDisturbActive(NotificationManager.INTERRUPTION_FILTER_UNKNOWN))
    }
}
