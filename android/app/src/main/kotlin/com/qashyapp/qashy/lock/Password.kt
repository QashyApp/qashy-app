package com.qashyapp.qashy.lock

import java.nio.CharBuffer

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
        // The same few characters over and over are soon guessed, however many.
        password.toSet().size < 5 -> 1
        password.length >= 14 || (password.length >= 12 && kinds >= 3) -> 3
        password.length >= 10 || kinds >= 3 -> 2
        else -> 1
    }
}

/** Hands [use] the password as bytes, and wipes them after. */
internal inline fun <T> withBytes(password: CharSequence, use: (ByteArray) -> T): T {
    val buffer = Charsets.UTF_8.encode(CharBuffer.wrap(password))
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    return try {
        use(bytes)
    } finally {
        bytes.fill(0)
        buffer.array().fill(0)
    }
}
