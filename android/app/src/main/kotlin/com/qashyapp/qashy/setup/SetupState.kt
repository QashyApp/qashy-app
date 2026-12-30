package com.qashyapp.qashy.setup

import java.util.Currency
import org.json.JSONArray
import org.json.JSONObject

/**
 * First setup's answers as they go into saved instance state. Passwords are never here: a setup
 * resumed past the password step with a password lock has to ask for it again.
 */
internal data class SetupState(
    val steps: List<Step>,
    val currency: String,
    val lock: LockChoice,
    val biometricLock: Boolean,
    val biometricUnlock: Boolean,
    val lockedReminders: Boolean,
    val lockedWidgets: Boolean,
    val period: BudgetPeriod,
    val picked: Pair<String, Int>?,
    val hasBudget: Boolean,
    val copied: Int?,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("steps", JSONArray(steps.map { it.name }))
        .put("currency", currency)
        .put("lock", lock.name)
        .put("biometricLock", biometricLock)
        .put("biometricUnlock", biometricUnlock)
        .put("lockedReminders", lockedReminders)
        .put("lockedWidgets", lockedWidgets)
        .put("period", period.name)
        .putOpt("picked", picked?.let { (code, amount) -> JSONObject().put("currency", code).put("amount", amount) })
        .put("hasBudget", hasBudget)
        .putOpt("copied", copied)

    /** Never resumes after the password step without the password, once it is asked for. */
    fun afterRestore(passwordOn: Boolean): SetupState {
        if (lock != LockChoice.Password || passwordOn) return this
        val last = steps.lastOrNull()
        val afterLock = setOf(Step.Password, Step.Budget, Step.Look, Step.Custom, Step.Done)
        if (last !in afterLock) return this
        val passwordAt = steps.indexOfLast { it == Step.Password }
        val trimmed = if (passwordAt >= 0) {
            steps.take(passwordAt + 1)
        } else {
            val lockAt = steps.indexOfLast { it == Step.Lock }
            if (lockAt >= 0) steps.take(lockAt + 1) + Step.Password else listOf(Step.Welcome, Step.Currency, Step.Lock, Step.Password)
        }
        return copy(steps = trimmed)
    }

    companion object {
        fun read(text: String): SetupState? = runCatching {
            val json = JSONObject(text)
            val currency = json.getString("currency")
            Currency.getInstance(currency)
            val steps = json.getJSONArray("steps").let { array ->
                (0 until array.length()).mapNotNull { index -> runCatching { enumValueOf<Step>(array.getString(index)) }.getOrNull() }
            }.ifEmpty { listOf(Step.Welcome) }
            val picked = json.optJSONObject("picked")?.let { pair ->
                val code = pair.getString("currency")
                Currency.getInstance(code)
                code to pair.getInt("amount")
            }
            SetupState(
                steps = steps,
                currency = currency,
                lock = enumValueOf<LockChoice>(json.getString("lock")),
                biometricLock = json.optBoolean("biometricLock", false),
                biometricUnlock = json.optBoolean("biometricUnlock", false),
                lockedReminders = json.optBoolean("lockedReminders", true),
                lockedWidgets = json.optBoolean("lockedWidgets", false),
                period = enumValueOf<BudgetPeriod>(json.getString("period")),
                picked = picked,
                hasBudget = json.optBoolean("hasBudget", false),
                copied = if (json.isNull("copied")) null else json.getInt("copied"),
            )
        }.getOrNull()
    }
}
