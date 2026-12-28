package com.qashyapp.qashy.data

import org.json.JSONObject

/** What a budget widget draws. */
enum class WidgetChart { Ring, Bar, Tank, Days }

/**
 * A widget's look where it does not follow the app's: its style, how solid its card is in percent, and
 * an accent and a card color as 0xRRGGBB, where it has its own.
 */
data class OwnLook(val style: Style, val opacity: Int, val accent: Int? = null, val background: Int? = null)

/** How one widget is drawn. [chart] and [filled] only mean something to a budget widget. */
data class WidgetLook(
    val chart: WidgetChart = WidgetChart.Ring,
    /** The whole card in the accent. */
    val filled: Boolean = false,
    /** Null follows the app's look. */
    val own: OwnLook? = null,
)

internal fun WidgetLook.stored(): String {
    val json = JSONObject().put("chart", chart.name).put("filled", filled)
    own?.let {
        json.put("style", it.style.name).put("opacity", it.opacity)
        it.accent?.let { color -> json.put("accent", hexColor(color)) }
        it.background?.let { color -> json.put("background", hexColor(color)) }
    }
    return json.toString()
}

/** What [stored] wrote, or the name of a look from when a widget was picked from a list of five. */
internal fun readWidgetLook(stored: String): WidgetLook? {
    when (stored) {
        "Ring" -> return WidgetLook(WidgetChart.Ring)
        "Number" -> return WidgetLook(WidgetChart.Bar)
        "Accent" -> return WidgetLook(WidgetChart.Bar, filled = true)
        "Tank" -> return WidgetLook(WidgetChart.Tank)
        "Days" -> return WidgetLook(WidgetChart.Days)
    }
    val json = runCatching { JSONObject(stored) }.getOrNull() ?: return null
    val style = Style.entries.firstOrNull { it.name == json.optString("style") }
    return WidgetLook(
        chart = enumOr(json.optString("chart"), WidgetChart.Ring),
        filled = json.optBoolean("filled"),
        own = style?.let {
            OwnLook(it, json.optInt("opacity", 100).coerceIn(0, 100), readColor(json.opt("accent")), readColor(json.opt("background")))
        },
    )
}
