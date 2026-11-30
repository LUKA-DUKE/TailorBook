package com.tailorbook.app.domain

enum class Gender { FEMALE, MALE }

/** One standard measurement. Ranges are plausible adult values in inches (warning only). */
data class MeasurementSpec(val key: String, val range: ClosedFloatingPointRange<Double>)

object MeasurementTemplates {
    val female: List<MeasurementSpec> = listOf(
        MeasurementSpec("bust", 20.0..70.0),
        MeasurementSpec("under_bust", 18.0..65.0),
        MeasurementSpec("waist", 18.0..70.0),
        MeasurementSpec("hip", 24.0..80.0),
        MeasurementSpec("shoulder", 10.0..26.0),
        MeasurementSpec("blouse_length", 12.0..40.0),
        MeasurementSpec("sleeve_length", 3.0..36.0),
        MeasurementSpec("round_sleeve", 6.0..26.0),
        MeasurementSpec("armhole", 10.0..30.0),
        MeasurementSpec("neck", 10.0..25.0),
        MeasurementSpec("nipple_to_nipple", 5.0..14.0),
        MeasurementSpec("shoulder_to_nipple", 6.0..18.0),
        MeasurementSpec("shoulder_to_under_bust", 8.0..22.0),
        MeasurementSpec("gown_length", 30.0..70.0),
        MeasurementSpec("skirt_length", 14.0..50.0),
        MeasurementSpec("thigh", 14.0..40.0),
        MeasurementSpec("knee", 10.0..28.0),
        MeasurementSpec("trouser_length", 26.0..50.0),
        MeasurementSpec("ankle", 6.0..18.0),
    )

    val male: List<MeasurementSpec> = listOf(
        MeasurementSpec("chest", 26.0..70.0),
        MeasurementSpec("waist", 22.0..70.0),
        MeasurementSpec("hip", 26.0..80.0),
        MeasurementSpec("shoulder", 12.0..28.0),
        MeasurementSpec("neck", 11.0..25.0),
        MeasurementSpec("sleeve_length", 3.0..38.0),
        MeasurementSpec("round_sleeve", 8.0..28.0),
        MeasurementSpec("top_length", 20.0..60.0),
        MeasurementSpec("trouser_length", 28.0..52.0),
        MeasurementSpec("thigh", 16.0..42.0),
        MeasurementSpec("knee", 12.0..30.0),
        MeasurementSpec("bottom", 10.0..30.0),
        MeasurementSpec("cap_size", 18.0..26.0),
    )

    fun forGender(g: Gender): List<MeasurementSpec> = if (g == Gender.FEMALE) female else male

    private val ranges: Map<String, ClosedFloatingPointRange<Double>> by lazy {
        // When a key exists in both lists, accept the wider combined range.
        (female + male).groupBy { it.key }.mapValues { (_, specs) ->
            specs.minOf { it.range.start }..specs.maxOf { it.range.endInclusive }
        }
    }

    fun rangeFor(key: String): ClosedFloatingPointRange<Double>? = ranges[key]

    fun isStandardKey(key: String): Boolean = ranges.containsKey(key)

    /** Custom keys are stored as "custom:<label>" so they never collide with standard keys. */
    fun customKey(label: String): String = "custom:" + label.trim().lowercase()
    fun isCustom(key: String): Boolean = key.startsWith("custom:")
}
