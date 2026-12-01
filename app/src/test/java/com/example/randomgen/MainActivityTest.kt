package com.example.randomgen

import android.content.DialogInterface
import android.content.res.Configuration
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.example.randomgen.databinding.DialogGeneratorSettingsBinding
import com.example.randomgen.databinding.ViewRandomSectionBinding
import com.google.android.material.button.MaterialButton
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityTest {
    @Before fun setUp() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("MainActivity", 0).edit().clear().commit()
    }

    @Test fun invalidSettingsStayOpenAndNormalizedSettingsPersistAcrossRestart() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val (dialog, fields) = openSettings(activity)
        assertEquals(R.id.independentStyle, fields.generatorStyle.checkedRadioButtonId)
        fields.generatorStyle.check(R.id.combinedStyle)
        fields.exceptionsA.setText("8, 1, 8")
        fields.exceptionsB.setText("0")
        save(dialog)
        assertTrue(dialog.isShowing)
        assertNotNull(fields.exceptionsBField.error)
        fields.exceptionsB.setText("2")
        save(dialog)
        assertFalse(dialog.isShowing)
        controller.pause().stop().destroy()

        val restarted = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertTrue(restarted.findViewById<MaterialButton>(R.id.combinedResult).isShown)
        val (reopened, saved) = openSettings(restarted)
        assertEquals("1, 8", saved.exceptionsA.text.toString())
        assertEquals("2", saved.exceptionsB.text.toString())
        assertEquals(R.id.combinedStyle, saved.generatorStyle.checkedRadioButtonId)
        saved.numberOfParts.check(R.id.onePart)
        assertFalse(saved.styleSettings.isShown)
        save(reopened)
        assertFalse(restarted.findViewById<MaterialButton>(R.id.combinedResult).isShown)
        assertTrue(section(restarted, R.id.sectionA).tvResult.isShown)
        assertFalse(section(restarted, R.id.sectionB).root.isShown)
    }

    @Test fun switchingStylesPreservesResultsAndCyclesAndCombinedRevealsBothTogether() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val a = section(activity, R.id.sectionA)
        val b = section(activity, R.id.sectionB)
        a.etMaxValue.setText("2")
        b.etMaxValue.setText("3")
        a.tvResult.performClick()
        b.tvResult.performClick()
        assertFalse(a.tvResult.isClickable)
        assertFalse(b.tvResult.isClickable)
        a.tvResult.performClick()
        advance(600)
        val firstA = a.tvResult.text.toString()
        val firstB = b.tvResult.text.toString()
        assertTrue(a.tvCycleStatus.text.contains("1 number(s) remaining"))
        assertTrue(b.tvCycleStatus.text.contains("2 number(s) remaining"))

        selectCombined(activity, true)
        val combined = activity.findViewById<MaterialButton>(R.id.combinedResult)
        assertEquals("PART A: $firstA\nPART B: $firstB", combined.text.toString())
        b.etMaxValue.setText("")
        combined.performClick()
        assertTrue(combined.isClickable)
        assertTrue(b.tvCycleStatus.text.startsWith("Enter a maximum"))
        b.etMaxValue.setText("1")
        combined.performClick()
        assertFalse(combined.isClickable)
        assertEquals("PART A: $firstA\nPART B: $firstB", combined.text.toString())
        advance(100)
        assertEquals("PART A: $firstA\nPART B: $firstB", combined.text.toString())
        combined.performClick()
        advance(240)
        val secondA = (3 - firstA.toInt()).toString()
        assertEquals("PART A: $secondA\nPART B: 1", combined.text.toString())
        assertTrue(combined.rotationX < 0f)
        assertFalse(combined.isClickable)
        advance(260)
        assertTrue(combined.isClickable)
        assertEquals(0f, combined.rotationX, 0f)

        selectCombined(activity, false)
        assertEquals(secondA, a.tvResult.text.toString())
        assertEquals("1", b.tvResult.text.toString())
        assertTrue(a.tvCycleStatus.text.startsWith("Cycle 1 complete"))
        assertTrue(b.tvCycleStatus.text.startsWith("Cycle 1 complete"))
    }

    @Test fun recreatingDuringAFlipRestoresAnUprightButtonAndKeepsTheDraw() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = section(controller.get(), R.id.sectionA)
        a.etMaxValue.setText("1")
        a.tvResult.performClick()
        advance(100)
        assertFalse(a.tvResult.isClickable)
        val landscape = Configuration(controller.get().resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
        }
        controller.configurationChange(landscape)
        assertTrue(a.tvResult.isClickable)
        val restored = section(controller.get(), R.id.sectionA)
        assertTrue(restored.tvResult.isClickable)
        assertEquals(0f, restored.tvResult.rotationX, 0f)
        assertEquals("1", restored.tvResult.text.toString())
        assertTrue(restored.tvCycleStatus.text.startsWith("Cycle 1 complete"))
        restored.tvResult.performClick()
        advance(600)
        assertTrue(restored.tvCycleStatus.text.startsWith("Cycle 2 complete"))
    }

    private fun selectCombined(activity: MainActivity, enabled: Boolean) {
        val (dialog, fields) = openSettings(activity)
        fields.generatorStyle.check(if (enabled) R.id.combinedStyle else R.id.independentStyle)
        save(dialog)
    }

    private fun openSettings(activity: MainActivity): Pair<AlertDialog, DialogGeneratorSettingsBinding> {
        activity.findViewById<View>(R.id.settingsButton).performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        val root = dialog.findViewById<View>(R.id.numberOfParts)!!.parent.parent as View
        return dialog to DialogGeneratorSettingsBinding.bind(root)
    }

    private fun save(dialog: AlertDialog) {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
    }

    private fun section(activity: MainActivity, id: Int) =
        ViewRandomSectionBinding.bind(activity.findViewById(id))

    private fun advance(millis: Long) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat((millis / 16).toInt()) { looper.idleFor(Duration.ofMillis(16)) }
        looper.idleFor(Duration.ofMillis(millis % 16))
    }
}
