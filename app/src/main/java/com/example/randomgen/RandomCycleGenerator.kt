package com.example.randomgen

import kotlin.random.Random

internal fun parseExceptions(text: String): List<Int>? {
    if (text.isBlank()) return emptyList()
    val exceptions = sortedSetOf<Int>()
    for (entry in text.split(',')) {
        val token = entry.trim()
        if (token.isEmpty() || token.any { it !in '0'..'9' }) return null
        val number = token.toIntOrNull()?.takeIf { it > 0 } ?: return null
        exceptions.add(number)
    }
    return exceptions.toList()
}

internal data class RandomOutput(val value: Int, val status: String)

internal class RandomCycleGenerator(
    private val max: Int,
    private val repeatEnabled: Boolean,
    exceptions: List<Int>
) {
    private val excluded = exceptions.takeWhile { it <= max }
    val eligibleCount = max - excluded.size
    private var cycleNumber = 1
    private val swaps = mutableMapOf<Int, Int>()
    private var remaining = eligibleCount

    fun nextValue(): RandomOutput {
        check(eligibleCount > 0)
        if (repeatEnabled) {
            return RandomOutput(
                value = valueAt(Random.nextInt(eligibleCount)),
                status = "Repeat enabled: $eligibleCount eligible number(s) in 1..$max"
            )
        }

        if (remaining == 0) {
            cycleNumber += 1
            remaining = eligibleCount
        }

        // Shuffle eligible ranks lazily so even the largest range needs no full list.
        val index = Random.nextInt(remaining)
        val rank = swaps[index] ?: index
        val last = --remaining
        val lastRank = swaps.remove(last) ?: last
        if (index != last) swaps[index] = lastRank
        val status = if (remaining == 0) {
            "Cycle $cycleNumber complete (all numbers used). Next click starts cycle ${cycleNumber + 1}."
        } else {
            "Cycle $cycleNumber in progress: $remaining number(s) remaining."
        }
        return RandomOutput(valueAt(rank), status)
    }

    private fun valueAt(rank: Int): Int {
        val ordinal = rank + 1
        var low = 0
        var high = excluded.size
        // After removing earlier exclusions, excluded[mid] - mid is the
        // eligible ordinal at which this exclusion starts shifting values.
        while (low < high) {
            val mid = low + (high - low) / 2
            if (excluded[mid] - mid <= ordinal) low = mid + 1 else high = mid
        }
        return ordinal + low
    }
}

internal enum class DrawError { INVALID_MAXIMUM, NO_ELIGIBLE_NUMBERS }

internal class GeneratorPart {
    private data class Configuration(val maximum: Int?, val repeat: Boolean, val exceptions: List<Int>)

    private var configuration: Configuration? = null
    private var generator: RandomCycleGenerator? = null

    val error: DrawError?
        get() = when {
            configuration?.maximum == null -> DrawError.INVALID_MAXIMUM
            generator?.eligibleCount == 0 -> DrawError.NO_ELIGIBLE_NUMBERS
            else -> null
        }

    fun configure(maximumText: String, repeat: Boolean, exceptions: List<Int>): Boolean {
        val maximum = maximumText.toIntOrNull()?.takeIf { it > 0 }
        val updated = Configuration(maximum, repeat, exceptions)
        if (updated == configuration) return false
        configuration = updated
        generator = maximum?.let { RandomCycleGenerator(it, repeat, exceptions) }
        return true
    }

    fun draw(): RandomOutput? = if (error == null) generator?.nextValue() else null

    fun drawTogether(other: GeneratorPart): Pair<RandomOutput, RandomOutput>? {
        if (error != null || other.error != null) return null
        return checkNotNull(draw()) to checkNotNull(other.draw())
    }
}
