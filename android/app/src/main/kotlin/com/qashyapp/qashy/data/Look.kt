package com.qashyapp.qashy.data

/** How round the app's corners are. */
enum class Corners { Round, Soft, Sharp }

/** How much room things take. */
enum class Spacing { Roomy, Compact }

/** The bar at the bottom: docked to the screen's edges, or a pill floating above them. */
enum class BarStyle { Dock, Pill }

/** Where the + is: in the screen's corner, beside the pill, or in the middle of the bar. */
enum class PlusPlace { Corner, Beside, Middle }

/** What a swipe on a row does. [Own] is what only some lists have: a budget goes on Home, a subscription pauses. */
enum class Swipe { Delete, Edit, Duplicate, Own, Off }

/** What a swipe each way does on one list's rows. */
data class Swipes(val left: Swipe, val right: Swipe)

/**
 * How the app is shaped and handled, as chosen under Appearance. It stays on this phone and goes into its
 * backups. Left alone, the app looks as it did before there was a choice.
 */
data class Look(
    val corners: Corners = Corners.Round,
    val spacing: Spacing = Spacing.Roomy,
    val bar: BarStyle = BarStyle.Dock,
    val plus: PlusPlace = PlusPlace.Corner,
    /** Whether the bar's icons have their names under them. */
    val names: Boolean = true,
    val expenses: Swipes = Swipes(Swipe.Delete, Swipe.Edit),
    val budgets: Swipes = Swipes(Swipe.Delete, Swipe.Own),
    val subs: Swipes = Swipes(Swipe.Delete, Swipe.Own),
) {
    /** Where the + goes: beside needs the pill, so under a dock it waits in the corner. */
    val plusAt: PlusPlace
        get() = if (bar == BarStyle.Dock && plus == PlusPlace.Beside) PlusPlace.Corner else plus
}
