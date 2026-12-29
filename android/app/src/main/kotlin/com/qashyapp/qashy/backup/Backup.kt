package com.qashyapp.qashy.backup

import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Bend
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Clarity
import com.qashyapp.qashy.data.Corners
import com.qashyapp.qashy.data.Ground
import com.qashyapp.qashy.data.Letters
import com.qashyapp.qashy.data.Edges
import com.qashyapp.qashy.data.HomeBlock
import com.qashyapp.qashy.data.HomeLayout
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.data.SavedLook
import com.qashyapp.qashy.data.Spacing
import com.qashyapp.qashy.data.StartTab
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.Swipe
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.UNCATEGORIZED

/** The shape a backup asks for. A choice it leaves out stays as the phone has it. */
data class BackupLook(
    val corners: Corners? = null,
    val spacing: Spacing? = null,
    val bar: BarStyle? = null,
    val plus: PlusPlace? = null,
    val names: Boolean? = null,
    val expenseLeft: Swipe? = null,
    val expenseRight: Swipe? = null,
    val budgetLeft: Swipe? = null,
    val budgetRight: Swipe? = null,
    val subLeft: Swipe? = null,
    val subRight: Swipe? = null,
    val homeOrder: List<HomeBlock>? = null,
    val homeHidden: Set<HomeBlock>? = null,
    val style: Style? = null,
    val clarity: Clarity? = null,
    val bend: Bend? = null,
    val ground: Ground? = null,
    val letters: Letters? = null,
    val edges: Edges? = null,
) {
    fun over(look: Look) = Look(
        corners ?: look.corners,
        spacing ?: look.spacing,
        bar ?: look.bar,
        plus ?: look.plus,
        names ?: look.names,
        // An expense has nothing of its own to swipe to.
        Swipes(
            expenseLeft?.takeIf { it != Swipe.Own } ?: look.expenses.left,
            expenseRight?.takeIf { it != Swipe.Own } ?: look.expenses.right,
        ),
        Swipes(budgetLeft ?: look.budgets.left, budgetRight ?: look.budgets.right),
        Swipes(subLeft ?: look.subs.left, subRight ?: look.subs.right),
        HomeLayout.read(homeOrder, homeHidden, look.home),
        style ?: look.style,
        clarity ?: look.clarity,
        bend ?: look.bend,
        ground ?: look.ground,
        letters ?: look.letters,
        edges ?: look.edges,
    )
}

/** The settings a backup carries: none about the lock, and none that only mean something on one phone. */
data class BackupSettings(
    val currency: String,
    val theme: ThemeMode,
    val accent: Accent,
    val budgetLook: BudgetLook,
    val homeBudget: String?,
    val preserveHistory: Boolean,
    val look: BackupLook = BackupLook(),
    /** The saved looks. Null from a backup made before there were any, which leaves the phone's own. */
    val savedLooks: List<SavedLook>? = null,
    /** Colors picked by hand. Null is none, which a restore puts back too, as it does the accent. */
    val customAccent: Int? = null,
    val customBackground: Int? = null,
    /** The tab to open on. Null leaves the phone's own. */
    val startTab: StartTab? = null,
)

/** The lock chosen in first setup, for a restore made there. */
data class LockChoices(val biometricLock: Boolean, val lockedReminders: Boolean, val lockedWidgets: Boolean)

/** A restore's settings, which are written after its records. [lock] is set in first setup. */
data class Restoring(val settings: BackupSettings, val lock: LockChoices? = null)

/** Everything a backup holds. Exchange rates are left out: they can be fetched again. */
data class Backup(
    val createdAt: Long,
    val settings: BackupSettings,
    val categories: List<Category>,
    val expenses: List<Expense>,
    val budgets: List<Plan>,
    val subscriptions: List<Subscription>,
    val images: List<Image>,
)

val Backup.counts
    get() = Counts(expenses.size, budgets.size, subscriptions.size, categories.count { it.id != UNCATEGORIZED })

/** Not a Qashy backup, or a damaged one. */
class BadBackup(cause: Throwable? = null) : Exception(cause)

/** Too much to fit in a backup that could be read back. */
class BackupTooLarge : Exception()

/** Written by a newer Qashy than this one. */
class NewerBackup : Exception()
