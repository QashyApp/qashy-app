package com.qashyapp.qashy.data

/** How round the app's corners are. */
enum class Corners { Round, Soft, Sharp }

/** How much room things take. */
enum class Spacing { Roomy, Compact }

/**
 * How the app is shaped, as chosen under Appearance. It stays on this phone and goes into its
 * backups. Left alone, the app looks as it did before there was a choice.
 */
data class Look(val corners: Corners = Corners.Round, val spacing: Spacing = Spacing.Roomy)
