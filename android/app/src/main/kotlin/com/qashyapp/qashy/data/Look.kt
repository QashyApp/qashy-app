package com.qashyapp.qashy.data

/** How round the app's corners are. */
enum class Corners { Round, Soft, Sharp }

/** How much room things take. */
enum class Spacing { Roomy, Compact }

/** The bar at the bottom: docked to the screen's edges, or a pill floating above them. */
enum class BarStyle { Dock, Pill }

/** Where the + is: in the screen's corner, beside the pill, or in the middle of the bar. */
enum class PlusPlace { Corner, Beside, Middle }

/**
 * How the app is shaped, as chosen under Appearance. It stays on this phone and goes into its
 * backups. Left alone, the app looks as it did before there was a choice.
 */
data class Look(
    val corners: Corners = Corners.Round,
    val spacing: Spacing = Spacing.Roomy,
    val bar: BarStyle = BarStyle.Dock,
    val plus: PlusPlace = PlusPlace.Corner,
    /** Whether the bar's icons have their names under them. */
    val names: Boolean = true,
) {
    /** Where the + goes: beside needs the pill, so under a dock it waits in the corner. */
    val plusAt: PlusPlace
        get() = if (bar == BarStyle.Dock && plus == PlusPlace.Beside) PlusPlace.Corner else plus
}
