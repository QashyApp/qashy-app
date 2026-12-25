package com.qashyapp.qashy.lock

const val MIN_PASSWORD = 8

/** 0 too short, 1 weak, 2 good, 3 strong. */
fun passwordStrength(password: CharSequence): Int {
    if (password.length < MIN_PASSWORD) return 0
    val kinds = listOf(
        password.any { it.isLowerCase() },
        password.any { it.isUpperCase() },
        password.any { it.isDigit() },
        password.any { !it.isLetterOrDigit() },
    ).count { it }
    return when {
        password.length >= 14 || (password.length >= 12 && kinds >= 3) -> 3
        password.length >= 10 || kinds >= 3 -> 2
        else -> 1
    }
}
