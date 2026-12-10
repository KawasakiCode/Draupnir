package app.financetracker

import app.financetracker.data.prefs.AmountPrivacy
import app.financetracker.ui.design.AmountPrivacyOverride
import app.financetracker.ui.design.Sensitivity
import app.financetracker.ui.design.hides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountPrivacyTest {

    @Test
    fun eachSettingHidesWhatItSays() {
        assertFalse(AmountPrivacy.OFF.hides(Sensitivity.TOTAL))
        assertFalse(AmountPrivacy.OFF.hides(Sensitivity.DETAIL))
        assertTrue(AmountPrivacy.TOTALS.hides(Sensitivity.TOTAL))
        assertFalse(AmountPrivacy.TOTALS.hides(Sensitivity.DETAIL))
        assertTrue(AmountPrivacy.EVERYTHING.hides(Sensitivity.TOTAL))
        assertTrue(AmountPrivacy.EVERYTHING.hides(Sensitivity.DETAIL))
    }

    /** The eye hides everything, and a second tap goes back to the saved setting. */
    @Test
    fun eyeHidesEverythingThenReturnsToTheSetting() {
        for (saved in listOf(AmountPrivacy.OFF, AmountPrivacy.TOTALS)) {
            val eye = AmountPrivacyOverride()
            eye.toggle(saved)
            assertEquals(AmountPrivacy.EVERYTHING, eye.value.value)
            eye.toggle(AmountPrivacy.EVERYTHING)
            assertNull(eye.value.value)
        }
    }

    /** With everything hidden by the setting, the eye reveals instead, for a moment. */
    @Test
    fun eyeRevealsWhenTheSettingHidesEverything() {
        val eye = AmountPrivacyOverride()
        eye.toggle(AmountPrivacy.EVERYTHING)
        assertEquals(AmountPrivacy.OFF, eye.value.value)
        eye.toggle(AmountPrivacy.OFF)
        assertNull(eye.value.value)
    }
}
