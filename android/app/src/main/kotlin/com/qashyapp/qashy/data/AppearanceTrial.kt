package com.qashyapp.qashy.data

import com.qashyapp.qashy.backup.carried
import com.qashyapp.qashy.backup.readBackupLook
import com.qashyapp.qashy.backup.toJson
import org.json.JSONObject

/** A look tried in setup or its offer, kept in saved instance state across a kill. */
internal fun Settings.trialJson(): String = JSONObject()
    .put("theme", theme.name)
    .put("accent", accent.name)
    .putOpt("customAccent", customAccent?.let(::hexColor))
    .putOpt("customBackground", customBackground?.let(::hexColor))
    .put("budgetLook", budgetLook.name)
    .put("look", look.carried().toJson())
    .toString()

internal fun readTrial(text: String): Settings? = runCatching {
    val json = JSONObject(text)
    val plain = Settings()
    plain.copy(
        theme = enumOr(json.optString("theme"), plain.theme),
        accent = enumOr(json.optString("accent"), plain.accent),
        customAccent = readColor(json.opt("customAccent")),
        customBackground = readColor(json.opt("customBackground")),
        budgetLook = enumOr(json.optString("budgetLook"), plain.budgetLook),
        look = readBackupLook(json.getJSONObject("look")).over(plain.look),
    )
}.getOrNull()
