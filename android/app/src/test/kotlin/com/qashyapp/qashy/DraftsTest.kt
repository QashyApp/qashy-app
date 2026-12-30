package com.qashyapp.qashy

import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.budget.BudgetDraft
import com.qashyapp.qashy.data.readTrial
import com.qashyapp.qashy.data.trialJson
import com.qashyapp.qashy.expense.ExpenseDraft
import com.qashyapp.qashy.subs.SubDraft
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftsTest {
    private val day = LocalDate.of(2026, 12, 30)

    private fun draft() = ExpenseDraft(null, "ILS", day).apply { "12".forEach(::press) }
    private fun sub() = SubDraft(null, "ILS", day).apply { "12".forEach(::press) }
    private fun budget() = BudgetDraft(null, "ILS", day, wasOnHome = false).apply { "12".forEach(::press) }

    @Test
    fun savedStringsWaitBehindTheLockUntilAScreenClaimsThem() {
        val json = draft().toJson()
        val drafts = Drafts()
        drafts.load(mapOf(DRAFT_EXPENSE to json, DRAFT_SETUP to "setup"))

        assertNull(drafts.expense)
        assertEquals(mapOf(DRAFT_EXPENSE to json, DRAFT_SETUP to "setup"), drafts.strings())
        assertEquals(json, drafts.take(DRAFT_EXPENSE))
        drafts.save(DRAFT_EXPENSE, null)
        assertNull(drafts.strings()[DRAFT_EXPENSE])
    }

    @Test
    fun aLockParksLiveDraftsAndKeepsThemForUnlock() {
        val drafts = Drafts()
        val liveExpense = draft()
        val liveSub = sub()
        val liveBudget = budget()
        drafts.expense = liveExpense
        drafts.subscription = liveSub
        drafts.budget = liveBudget
        assertEquals(
            mapOf(DRAFT_EXPENSE to liveExpense.toJson(), DRAFT_SUBSCRIPTION to liveSub.toJson(), DRAFT_BUDGET to liveBudget.toJson()),
            drafts.strings(),
        )

        drafts.park()
        assertNull(drafts.expense)
        assertNull(drafts.subscription)
        assertNull(drafts.budget)
        assertEquals(liveExpense.toJson(), drafts.strings()[DRAFT_EXPENSE])
        assertEquals(liveSub.toJson(), drafts.strings()[DRAFT_SUBSCRIPTION])
        assertEquals(liveBudget.toJson(), drafts.strings()[DRAFT_BUDGET])
        // Another view model parking the same sheets must not drop them.
        drafts.park()
        assertEquals(liveExpense.toJson(), drafts.strings()[DRAFT_EXPENSE])

        val restored = ExpenseDraft.restore(drafts.take(DRAFT_EXPENSE)!!, null, "ILS", day)!!
        drafts.expense = restored
        drafts.save(DRAFT_EXPENSE, null)
        // While open, the live draft is what gets saved.
        assertEquals(restored.toJson(), drafts.strings()[DRAFT_EXPENSE])
        // Closing or saving it drops both.
        drafts.expense = null
        drafts.save(DRAFT_EXPENSE, null)
        assertNull(drafts.strings()[DRAFT_EXPENSE])
    }

    @Test
    fun anEraseDropsPendingAndLiveDrafts() {
        val drafts = Drafts()
        drafts.load(mapOf(DRAFT_EXPENSE to "{}", DRAFT_SETUP to "{}"))
        drafts.expense = draft()
        drafts.clear()
        assertNull(drafts.expense)
        assertEquals(emptyMap<String, String>(), drafts.strings())
        assertNull(drafts.take(DRAFT_EXPENSE))
    }

    @Test
    fun setupWatchesLiveAnswersUntilForgotten() {
        val drafts = Drafts()
        drafts.load(mapOf(DRAFT_SETUP to "old"))
        var state: String? = "new"
        assertEquals("old", drafts.setup { state })
        assertEquals("new", drafts.strings()[DRAFT_SETUP])
        state = null
        assertNull(drafts.strings()[DRAFT_SETUP])
        state = "fresh"
        drafts.forgetSetup()
        assertNull(drafts.strings()[DRAFT_SETUP])
    }

    @Test
    fun theTrialLookSurvivesWithoutLosingSwipesOrHomeOrder() {
        val look = Look(style = com.qashyapp.qashy.data.Style.Glass, bar = com.qashyapp.qashy.data.BarStyle.Pill, names = false)
        val settings = Settings(
            theme = ThemeMode.Light,
            accent = Accent.Rose,
            customAccent = 0x8592FF,
            customBackground = 0x0B2130,
            budgetLook = BudgetLook.Tank,
            look = look,
        )
        val restored = readTrial(settings.trialJson())!!
        assertEquals(settings.theme, restored.theme)
        assertEquals(settings.accent, restored.accent)
        assertEquals(settings.customAccent, restored.customAccent)
        assertEquals(settings.customBackground, restored.customBackground)
        assertEquals(settings.budgetLook, restored.budgetLook)
        assertEquals(settings.look, restored.look)
        assertNull(readTrial("not json"))
    }
}
