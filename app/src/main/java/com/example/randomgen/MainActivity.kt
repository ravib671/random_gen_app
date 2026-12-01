package com.example.randomgen

import android.animation.ValueAnimator
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.randomgen.databinding.ActivityMainBinding
import com.example.randomgen.databinding.DialogGeneratorSettingsBinding
import com.example.randomgen.databinding.ViewRandomSectionBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sectionA: SectionController
    private lateinit var sectionB: SectionController
    private lateinit var combinedFlip: ResultFlip
    private val preferences by lazy { getPreferences(MODE_PRIVATE) }
    private var partCount = 2
    private var combinedStyle = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val state = ViewModelProvider(this)[GeneratorScreenState::class.java]
        partCount = preferences.getInt("partCount", 2).coerceIn(1, 2)
        combinedStyle = preferences.getBoolean("combinedStyle", false)
        combinedFlip = ResultFlip(binding.combinedResult)
        sectionA = createSection(
            binding.sectionA, state.partA, R.string.section_a_title, "exceptionsA",
            savedInstanceState?.getBundle("partA")
        )
        sectionB = createSection(
            binding.sectionB, state.partB, R.string.section_b_title, "exceptionsB",
            savedInstanceState?.getBundle("partB")
        )
        binding.combinedResult.setOnClickListener { drawTogether() }
        binding.settingsButton.setOnClickListener { showSettings() }
        updatePartLayout()
    }

    private fun createSection(
        views: ViewRandomSectionBinding,
        state: GeneratorScreenState.Part,
        title: Int,
        exceptionsKey: String,
        controls: Bundle?
    ): SectionController {
        if (controls != null) {
            views.etMaxValue.setText(controls.getString("maximum"))
            views.switchRepeat.isChecked = controls.getBoolean("repeat")
        }
        val exceptions = parseExceptions(preferences.getString(exceptionsKey, "").orEmpty()).orEmpty()
        views.tvSectionTitle.setText(title)
        return SectionController(views, state, exceptions)
    }

    private fun showSettings() {
        val settings = DialogGeneratorSettingsBinding.inflate(layoutInflater)
        settings.numberOfParts.check(if (partCount == 2) R.id.twoParts else R.id.onePart)
        settings.generatorStyle.check(if (combinedStyle) R.id.combinedStyle else R.id.independentStyle)
        settings.styleSettings.isVisible = partCount == 2
        settings.numberOfParts.setOnCheckedChangeListener { _, id ->
            settings.styleSettings.isVisible = id == R.id.twoParts
        }
        settings.exceptionsA.setText(sectionA.exceptions.joinToString())
        settings.exceptionsB.setText(sectionB.exceptions.joinToString())
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings)
            .setView(settings.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.save_settings, null)
            .show()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val exceptionsA = parseExceptions(settings.exceptionsA.text.toString())
            val exceptionsB = parseExceptions(settings.exceptionsB.text.toString())
            val error = getString(R.string.invalid_exceptions)
            settings.exceptionsAField.error = if (exceptionsA == null) error else null
            settings.exceptionsBField.error = if (exceptionsB == null) error else null
            if (exceptionsA == null || exceptionsB == null) {
                (if (exceptionsA == null) settings.exceptionsA else settings.exceptionsB).requestFocus()
                return@setOnClickListener
            }

            finishFlips()
            partCount = if (settings.numberOfParts.checkedRadioButtonId == R.id.twoParts) 2 else 1
            combinedStyle = settings.generatorStyle.checkedRadioButtonId == R.id.combinedStyle
            preferences.edit()
                .putInt("partCount", partCount)
                .putBoolean("combinedStyle", combinedStyle)
                .putString("exceptionsA", exceptionsA.joinToString(","))
                .putString("exceptionsB", exceptionsB.joinToString(","))
                .apply()
            sectionA.setExceptions(exceptionsA)
            sectionB.setExceptions(exceptionsB)
            updatePartLayout()
            dialog.dismiss()
        }
    }

    private fun updatePartLayout() {
        val showTwoParts = partCount == 2
        val showCombined = showTwoParts && combinedStyle
        binding.sectionB.root.isVisible = showTwoParts
        binding.sectionA.tvSectionTitle.isVisible = showTwoParts
        binding.sectionA.tvResult.isVisible = !showCombined
        binding.sectionB.tvResult.isVisible = !showCombined
        binding.combinedResult.isVisible = showCombined
        val height = if (showTwoParts) R.dimen.result_height else R.dimen.single_result_height
        binding.sectionA.tvResult.minimumHeight = resources.getDimensionPixelSize(height)
        if (showCombined) renderCombinedResult()
    }

    private fun drawTogether() {
        if (combinedFlip.isRunning) return
        val outputs = sectionA.generator.drawTogether(sectionB.generator)
        if (outputs == null) {
            sectionA.showValidation()
            sectionB.showValidation()
            return
        }
        val color = randomBoxColor()
        combinedFlip.start {
            sectionA.reveal(outputs.first, color)
            sectionB.reveal(outputs.second, color)
            renderCombinedResult()
        }
    }

    private fun renderCombinedResult() {
        val first = sectionA.result
        val second = sectionB.result
        val color = (first ?: second)?.color ?: return
        val placeholder = getString(R.string.no_result)
        binding.combinedResult.text = getString(
            R.string.combined_results,
            first?.value?.toString() ?: placeholder,
            second?.value?.toString() ?: placeholder
        )
        tintResult(binding.combinedResult, color)
    }

    private fun finishFlips() {
        sectionA.finishFlip()
        sectionB.finishFlip()
        combinedFlip.finish()
    }

    override fun onStop() {
        finishFlips()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // The included panels share child IDs, so save their inputs separately.
        outState.putBundle("partA", sectionA.saveControls())
        outState.putBundle("partB", sectionB.saveControls())
    }

    private inner class SectionController(
        private val views: ViewRandomSectionBinding,
        private val state: GeneratorScreenState.Part,
        initialExceptions: List<Int>
    ) {
        private val flip = ResultFlip(views.tvResult)
        val generator get() = state.generator
        val result get() = state.result
        var exceptions = initialExceptions
            private set

        init {
            updateConfiguration()
            renderResult()
            showValidation(showErrors = false)
            views.etMaxValue.doAfterTextChanged { updateConfiguration() }
            views.switchRepeat.setOnCheckedChangeListener { _, _ -> updateConfiguration() }
            views.tvResult.setOnClickListener {
                if (flip.isRunning) return@setOnClickListener
                val output = generator.draw()
                if (output == null) {
                    showValidation()
                    return@setOnClickListener
                }
                val color = randomBoxColor()
                flip.start { reveal(output, color) }
            }
        }

        fun setExceptions(updated: List<Int>) {
            exceptions = updated
            updateConfiguration()
        }

        private fun updateConfiguration() {
            if (generator.configure(views.etMaxValue.text.toString(), views.switchRepeat.isChecked, exceptions)) {
                flip.finish()
                combinedFlip.finish()
                state.status = null
                views.tvCycleStatus.setText(R.string.cycle_status_placeholder)
            }
        }

        fun reveal(output: RandomOutput, color: Int) {
            state.result = GeneratorScreenState.Result(output.value, color)
            state.status = output.status
            renderResult()
            showValidation(showErrors = false)
        }

        fun showValidation(showErrors: Boolean = true) {
            views.tvCycleStatus.text = when (if (showErrors) generator.error else null) {
                DrawError.INVALID_MAXIMUM -> getString(R.string.invalid_maximum, Int.MAX_VALUE)
                DrawError.NO_ELIGIBLE_NUMBERS -> getString(R.string.no_eligible_numbers)
                null -> state.status ?: getString(R.string.cycle_status_placeholder)
            }
        }

        private fun renderResult() {
            val result = result ?: return
            views.tvResult.text = result.value.toString()
            tintResult(views.tvResult, result.color)
        }

        fun finishFlip() = flip.finish()

        fun saveControls() = Bundle().apply {
            putString("maximum", views.etMaxValue.text.toString())
            putBoolean("repeat", views.switchRepeat.isChecked)
        }
    }

    private fun tintResult(button: MaterialButton, color: Int) {
        button.backgroundTintList = ColorStateList.valueOf(color)
        button.setTextColor(if (ColorUtils.calculateLuminance(color) < 0.179) Color.WHITE else Color.BLACK)
    }

    private fun randomBoxColor() = Color.rgb(
        Random.nextInt(70, 256),
        Random.nextInt(70, 256),
        Random.nextInt(70, 256)
    )
}

internal class GeneratorScreenState : ViewModel() {
    data class Result(val value: Int, val color: Int)

    class Part {
        val generator = GeneratorPart()
        var result: Result? = null
        var status: String? = null
    }

    val partA = Part()
    val partB = Part()
}

private class ResultFlip(private val button: MaterialButton) {
    private var animator: ValueAnimator? = null
    val isRunning get() = animator != null

    init {
        button.cameraDistance = 8_000f * button.resources.displayMetrics.density
    }

    fun start(reveal: () -> Unit) {
        var revealed = false
        val flip = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 550L
            addUpdateListener { animation ->
                val progress = animation.animatedValue as Float
                // Swap faces while the button is edge-on so the new text is never mirrored.
                button.rotationX = 180f * (if (progress < 0.5f) progress else progress - 1f)
                if (progress >= 0.5f && !revealed) {
                    revealed = true
                    reveal()
                }
            }
            doOnEnd {
                button.rotationX = 0f
                button.isClickable = true
                animator = null
            }
        }
        animator = flip
        button.isClickable = false
        flip.start()
    }

    fun finish() {
        animator?.end()
    }
}
