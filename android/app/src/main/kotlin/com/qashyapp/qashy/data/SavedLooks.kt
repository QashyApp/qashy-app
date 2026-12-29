package com.qashyapp.qashy.data

import kotlin.random.Random
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * A look someone kept: all that Appearance offers but the swipes and Home's order. [look] holds those
 * two as they come, so that they never tell two saved looks apart.
 */
data class SavedLook(
    val id: String,
    val name: String,
    val theme: ThemeMode,
    val accent: Accent,
    val budgetLook: BudgetLook,
    val look: Look,
    val customAccent: Int? = null,
    val customBackground: Int? = null,
)

/** What a saved look would keep of these settings. */
fun Settings.dress(id: String = "", name: String = "") =
    SavedLook(id, name, theme, accent, budgetLook, look.keeping(Look()), customAccent, customBackground)

/** These settings with [saved] put on. */
fun Settings.wearing(saved: SavedLook) =
    copy(
        theme = saved.theme,
        accent = saved.accent,
        customAccent = saved.customAccent,
        customBackground = saved.customBackground,
        budgetLook = saved.budgetLook,
        look = saved.look.keeping(look),
    )

/** Whether [saved] is what is on now. */
fun Settings.wears(saved: SavedLook) =
    theme == saved.theme && budgetLook == saved.budgetLook && look.looksLike(saved.look) &&
        // A color picked by hand stands in for the accent, whichever that is.
        customAccent == saved.customAccent && (customAccent != null || accent == saved.accent) &&
        customBackground == saved.customBackground

/** Everything a saved look keeps picked by chance, and never what is on now. */
fun Settings.mixed(random: Random): Settings {
    while (true) {
        val bar = BarStyle.entries.random(random)
        val places = if (bar == BarStyle.Pill) PlusPlace.entries else PlusPlace.entries - PlusPlace.Beside
        val mix = copy(
            theme = listOf(ThemeMode.Light, ThemeMode.Dark).random(random),
            accent = Accent.entries.random(random),
            // Chance picks among the ready colors.
            customAccent = null,
            customBackground = null,
            budgetLook = BudgetLook.entries.random(random),
            look = look.copy(
                corners = Corners.entries.random(random),
                spacing = Spacing.entries.random(random),
                bar = bar,
                plus = places.random(random),
                // A bar without names is the rarer choice.
                names = random.nextInt(4) > 0,
                style = Style.entries.random(random),
                clarity = Clarity.entries.random(random),
                bend = Bend.entries.random(random),
                ground = Ground.entries.random(random),
                letters = Letters.entries.random(random),
                edges = Edges.entries.random(random),
            ),
        )
        if (!wears(mix.dress())) return mix
    }
}

internal fun SavedLook.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("theme", theme.name)
    .put("accent", accent.name)
    .put("budgetLook", budgetLook.name)
    .put("corners", look.corners.name)
    .put("spacing", look.spacing.name)
    .put("bar", look.bar.name)
    .put("plus", look.plus.name)
    .put("names", look.names)
    .put("style", look.style.name)
    .put("clarity", look.clarity.name)
    .put("bend", look.bend.name)
    .put("ground", look.ground.name)
    .put("letters", look.letters.name)
    .put("edges", look.edges.name)
    .putOpt("customAccent", customAccent?.let(::hexColor))
    .putOpt("customBackground", customBackground?.let(::hexColor))

/**
 * The saved looks in [array]. One without an id or a name is passed over, and a choice that is missing
 * or that only a newer Qashy knows is the plain one.
 */
internal fun readSavedLooks(array: JSONArray): List<SavedLook> =
    (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::savedLook) }.distinctBy { it.id }

private fun savedLook(json: JSONObject): SavedLook? {
    val id = (json.opt("id") as? String).orEmpty()
    val name = (json.opt("name") as? String).orEmpty().trim().take(LOOK_NAME_LENGTH)
    if (id.isEmpty() || name.isEmpty()) return null
    val plain = Look()
    return SavedLook(
        id,
        name,
        enumOr(json.opt("theme") as? String, ThemeMode.Dark),
        enumOr(json.opt("accent") as? String, Accent.Blue),
        enumOr(json.opt("budgetLook") as? String, BudgetLook.Ring),
        plain.copy(
            corners = enumOr(json.opt("corners") as? String, plain.corners),
            spacing = enumOr(json.opt("spacing") as? String, plain.spacing),
            bar = enumOr(json.opt("bar") as? String, plain.bar),
            plus = enumOr(json.opt("plus") as? String, plain.plus),
            names = json.opt("names") as? Boolean ?: plain.names,
            style = enumOr(json.opt("style") as? String, plain.style),
            clarity = enumOr(json.opt("clarity") as? String, plain.clarity),
            bend = enumOr(json.opt("bend") as? String, plain.bend),
            ground = enumOr(json.opt("ground") as? String, plain.ground),
            letters = enumOr(json.opt("letters") as? String, plain.letters),
            edges = enumOr(json.opt("edges") as? String, plain.edges),
        ),
        readColor(json.opt("customAccent")),
        readColor(json.opt("customBackground")),
    )
}

internal fun List<SavedLook>.toJsonArray(): JSONArray = JSONArray().also { array -> forEach { array.put(it.toJson()) } }

/** The one of [T] called [name], or [fallback] for a name that none has. */
internal inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback

/** A color as backups and saved looks write it: "#8592FF". */
internal fun hexColor(color: Int): String = "#%06X".format(Locale.ROOT, color and 0xFFFFFF)

/** The color [value] spells, or null for anything else. */
internal fun readColor(value: Any?): Int? = (value as? String)
    ?.takeIf { it.length == 7 && it[0] == '#' && it.drop(1).all { digit -> digit.digitToIntOrNull(16) != null } }
    ?.drop(1)?.toInt(16)

/** The longest name a saved look can have. */
const val LOOK_NAME_LENGTH = 24
