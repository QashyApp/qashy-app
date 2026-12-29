package com.qashyapp.qashy.data

/** How round the app's corners are. */
enum class Corners { Round, Soft, Sharp }

/** How much room things take. */
enum class Spacing { Roomy, Compact }

/** What the app is made of: solid cards, or glass that lets what is behind it through. */
enum class Style { Flat, Glass }

/** How much glass lets through. */
enum class Clarity { Clear, Tinted }

/** How strongly the edges of floating glass bend what is under them. */
enum class Bend { Low, Medium, High }

/** What lies behind everything under dark glass: see-through water, a night sky, or one light of the accent. */
enum class Ground { Water, Night, OneLight }

/** How letters and icons change color as the glass marking a choice passes: all at once, or only where it is. */
enum class Letters { AtOnce, Follow }

/** How bright the lit edges of glass are. */
enum class Edges { Bright, Soft, Faint }

/** The bar at the bottom: docked to the screen's edges, or a pill floating above them. */
enum class BarStyle { Dock, Pill }

/** Where the + is: in the screen's corner, beside the pill, or in the middle of the bar. */
enum class PlusPlace { Corner, Beside, Middle }

/** What a swipe on a row does. [Own] is what only some lists have: a budget goes on Home, a subscription pauses. */
enum class Swipe { Delete, Edit, Duplicate, Own, Off }

/** What a swipe each way does on one list's rows. */
data class Swipes(val left: Swipe, val right: Swipe)

/** A part of Home that can be moved or put away. Declared in the order Home starts with. */
enum class HomeBlock { Budget, Due, Upcoming, Categories, Budgets, Expenses }

/** The order Home's blocks come in, and which of them are put away. */
data class HomeLayout(
    val order: List<HomeBlock> = HomeBlock.entries,
    val hidden: Set<HomeBlock> = setOf(HomeBlock.Upcoming, HomeBlock.Categories, HomeBlock.Budgets),
) {
    val shown: List<HomeBlock> get() = order.filterNot { it in hidden }

    /** The blocks that are up put in the order of [now]. Those put away keep their places. */
    fun ordered(now: List<HomeBlock>): HomeLayout {
        val next = now.iterator()
        return copy(order = order.map { if (it in hidden) it else next.next() })
    }

    companion object {
        /**
         * [order] and [hidden] as read back, over [mine] where one says nothing. A block that [order]
         * doesn't know, such as one a newer Qashy brings, is up or away as [mine] has it.
         */
        fun read(order: List<HomeBlock>?, hidden: Set<HomeBlock>?, mine: HomeLayout = HomeLayout()): HomeLayout {
            val unsaid = if (order == null) emptySet() else mine.hidden - order.toSet()
            return HomeLayout(order?.let(::complete) ?: mine.order, hidden?.let { it + unsaid } ?: mine.hidden)
        }

        /** Each block of [kept] once, and any it lacks in its usual place. */
        private fun complete(kept: List<HomeBlock>): List<HomeBlock> {
            val order = kept.distinct().toMutableList()
            HomeBlock.entries.forEach { if (it !in order) order.add(minOf(it.ordinal, order.size), it) }
            return order
        }
    }
}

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
    val home: HomeLayout = HomeLayout(),
    val style: Style = Style.Flat,
    /** For glass alone. */
    val clarity: Clarity = Clarity.Clear,
    val bend: Bend = Bend.Medium,
    val ground: Ground = Ground.Water,
    val letters: Letters = Letters.AtOnce,
    val edges: Edges = Edges.Soft,
) {
    /** Where the + goes: beside needs the pill, so under a dock it waits in the corner. */
    val plusAt: PlusPlace
        get() = if (bar == BarStyle.Dock && plus == PlusPlace.Beside) PlusPlace.Corner else plus

    /** This look with the swipes and Home of [own], which a saved look keeps neither of. */
    fun keeping(own: Look): Look = copy(expenses = own.expenses, budgets = own.budgets, subs = own.subs, home = own.home)

    /** Whether the two are the same to look at, swipes and Home aside. */
    fun looksLike(other: Look): Boolean = shown() == other.keeping(this).shown()

    /** Only what can be seen: a dock's + waits in the corner, and Flat has no glass to set. */
    private fun shown(): Look = if (style == Style.Glass) {
        copy(plus = plusAt)
    } else {
        copy(plus = plusAt, clarity = Clarity.Clear, bend = Bend.Medium, ground = Ground.Water, letters = Letters.AtOnce, edges = Edges.Soft)
    }

    /** The ready-made glass one, as setup offers it. Every other choice stays. */
    fun inGlass(): Look = copy(style = Style.Glass, bar = BarStyle.Pill, plus = PlusPlace.Beside)

    /** What setup's Flat stands for, having started from [start]: its solid cards and its bar. */
    fun inFlat(start: Look): Look = if (start.style == Style.Flat) {
        copy(style = Style.Flat, bar = start.bar, plus = start.plus)
    } else {
        copy(style = Style.Flat, bar = BarStyle.Dock, plus = PlusPlace.Corner)
    }
}
