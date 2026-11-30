package com.tailorbook.app.ui.entry

import com.tailorbook.app.domain.Dates
import com.tailorbook.app.domain.Gender
import com.tailorbook.app.domain.MeasureUnit
import com.tailorbook.app.domain.MeasurementValidator
import com.tailorbook.app.domain.OrderStatus
import com.tailorbook.app.domain.UnitConverter
import org.json.JSONArray
import org.json.JSONObject

enum class EntryMode { NEW, NEW_ORDER, UPDATE_MEASUREMENTS, EDIT_CUSTOMER }
enum class Step { CUSTOMER, MEASUREMENTS, ORDER, SUMMARY }

fun EntryMode.steps(): List<Step> = when (this) {
    EntryMode.NEW -> listOf(Step.CUSTOMER, Step.MEASUREMENTS, Step.ORDER, Step.SUMMARY)
    EntryMode.NEW_ORDER -> listOf(Step.MEASUREMENTS, Step.ORDER, Step.SUMMARY)
    EntryMode.UPDATE_MEASUREMENTS -> listOf(Step.MEASUREMENTS)
    EntryMode.EDIT_CUSTOMER -> listOf(Step.CUSTOMER)
}

/** A measurement as typed (text in the current unit) plus its exact value in inches. */
data class MValue(val text: String = "", val inches: Double? = null)

data class CustomMeasurement(val label: String, val value: MValue)

/**
 * The whole wizard state. It is plain data so it can be saved as a JSON draft after
 * every change and restored exactly after a power cut.
 */
data class EntryForm(
    val mode: EntryMode = EntryMode.NEW,
    val stepIndex: Int = 0,
    val customerId: Long? = null,
    val existingSetId: Long? = null,
    val measurementsChanged: Boolean = false,
    val createdAt: Long = 0L,
    // Customer
    val name: String = "",
    val phone: String = "",
    val whatsappSame: Boolean = true,
    val whatsapp: String = "",
    val gender: Gender = Gender.FEMALE,
    val address: String = "",
    val photo: String? = null,
    // Measurements
    val unit: MeasureUnit = MeasureUnit.INCH,
    val template: Gender = Gender.FEMALE,
    val showOtherTemplate: Boolean = false,
    val values: Map<String, MValue> = emptyMap(),
    val customs: List<CustomMeasurement> = emptyList(),
    val measurementNotes: String = "",
    // Order + fabric
    val fabricType: String = "",
    val fabricOther: String = "",
    val colour: String = "",
    val yards: String = "",
    val fabricPhoto: String? = null,
    val stylePhoto: String? = null,
    val style: String = "",
    val orderDate: Long = Dates.today(),
    val deliveryDate: Long? = null,
    val total: String = "",
    val deposit: String = "",
    val status: OrderStatus = OrderStatus.PENDING,
    val orderNotes: String = "",
) {
    val steps: List<Step> get() = mode.steps()
    val step: Step get() = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    /** Re-renders every text in the new unit from the exact inch values (no drift). */
    fun withUnit(newUnit: MeasureUnit): EntryForm {
        if (newUnit == unit) return this
        fun conv(v: MValue) = v.inches?.let { MValue(UnitConverter.format(it, newUnit), it) } ?: v
        return copy(unit = newUnit, values = values.mapValues { conv(it.value) }, customs = customs.map { it.copy(value = conv(it.value)) })
    }

    fun typed(text: String): MValue = MValue(text, MeasurementValidator.parseToInches(text, unit))

    fun filledMeasurementCount(): Int = values.count { it.value.inches != null } + customs.count { it.value.inches != null }

    fun toJson(): String = JSONObject().apply {
        put("v", 1)
        put("mode", mode.name); put("stepIndex", stepIndex)
        customerId?.let { put("customerId", it) }; existingSetId?.let { put("existingSetId", it) }
        put("measurementsChanged", measurementsChanged); put("createdAt", createdAt)
        put("name", name); put("phone", phone); put("whatsappSame", whatsappSame); put("whatsapp", whatsapp)
        put("gender", gender.name); put("address", address); photo?.let { put("photo", it) }
        put("unit", unit.name); put("template", template.name); put("showOtherTemplate", showOtherTemplate)
        put("values", JSONObject().apply {
            values.forEach { (k, v) -> put(k, JSONObject().put("t", v.text).apply { v.inches?.let { put("i", it) } }) }
        })
        put("customs", JSONArray().apply {
            customs.forEach { c -> put(JSONObject().put("l", c.label).put("t", c.value.text).apply { c.value.inches?.let { put("i", it) } }) }
        })
        put("measurementNotes", measurementNotes)
        put("fabricType", fabricType); put("fabricOther", fabricOther); put("colour", colour); put("yards", yards)
        fabricPhoto?.let { put("fabricPhoto", it) }; stylePhoto?.let { put("stylePhoto", it) }
        put("style", style); put("orderDate", orderDate); deliveryDate?.let { put("deliveryDate", it) }
        put("total", total); put("deposit", deposit); put("status", status.name); put("orderNotes", orderNotes)
    }.toString()

    companion object {
        fun fromJson(json: String): EntryForm? = runCatching {
            val o = JSONObject(json)
            fun JSONObject.optLongOrNull(k: String) = if (has(k)) getLong(k) else null
            fun JSONObject.optStringOrNull(k: String) = if (has(k)) getString(k) else null
            fun JSONObject.mv() = MValue(optString("t"), if (has("i")) getDouble("i") else null)
            val vals = o.optJSONObject("values")
            val customsArr = o.optJSONArray("customs") ?: JSONArray()
            EntryForm(
                mode = EntryMode.valueOf(o.getString("mode")),
                stepIndex = o.optInt("stepIndex"),
                customerId = o.optLongOrNull("customerId"),
                existingSetId = o.optLongOrNull("existingSetId"),
                measurementsChanged = o.optBoolean("measurementsChanged"),
                createdAt = o.optLong("createdAt"),
                name = o.optString("name"), phone = o.optString("phone"),
                whatsappSame = o.optBoolean("whatsappSame", true), whatsapp = o.optString("whatsapp"),
                gender = Gender.valueOf(o.optString("gender", "FEMALE")), address = o.optString("address"),
                photo = o.optStringOrNull("photo"),
                unit = MeasureUnit.valueOf(o.optString("unit", "INCH")),
                template = Gender.valueOf(o.optString("template", "FEMALE")),
                showOtherTemplate = o.optBoolean("showOtherTemplate"),
                values = vals?.keys()?.asSequence()?.associateWith { vals.getJSONObject(it).mv() } ?: emptyMap(),
                customs = (0 until customsArr.length()).map { i ->
                    val c = customsArr.getJSONObject(i); CustomMeasurement(c.optString("l"), c.mv())
                },
                measurementNotes = o.optString("measurementNotes"),
                fabricType = o.optString("fabricType"), fabricOther = o.optString("fabricOther"),
                colour = o.optString("colour"), yards = o.optString("yards"),
                fabricPhoto = o.optStringOrNull("fabricPhoto"), stylePhoto = o.optStringOrNull("stylePhoto"),
                style = o.optString("style"), orderDate = o.optLong("orderDate", Dates.today()),
                deliveryDate = o.optLongOrNull("deliveryDate"),
                total = o.optString("total"), deposit = o.optString("deposit"),
                status = OrderStatus.parse(o.optString("status")), orderNotes = o.optString("orderNotes"),
            )
        }.getOrNull()
    }
}
