package com.qashyapp.qashy.lock

/** How long after leaving the app it stays open. */
enum class LockDelay(val millis: Long) { Now(0), OneMinute(60_000), FiveMinutes(300_000) }

/**
 * Both times come from the clock that counts from boot and includes sleep, so changing the phone's
 * date can't hold the app open.
 */
fun shouldLock(leftAt: Long, now: Long, delay: LockDelay): Boolean = now - leftAt >= delay.millis || now < leftAt
