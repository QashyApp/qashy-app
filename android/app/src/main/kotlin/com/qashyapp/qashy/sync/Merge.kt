package com.qashyapp.qashy.sync

/**
 * How one record stood after its latest change. Every change gets a number, and the higher number
 * wins. [phone] names who made it, to settle two equal numbers the same way everywhere. [born] is
 * the number from when the record was created, or brought back by Undo.
 */
data class Version(val number: Long, val phone: String, val deleted: Boolean, val born: Long = 0)

/**
 * Whether what arrived replaces what is here. A delete beats any edit, so nothing deleted comes
 * back unless someone brings it back. Otherwise the higher number wins.
 */
fun Version.beats(here: Version?): Boolean = when {
    here == null -> true
    born != here.born -> born > here.born
    here.deleted -> false
    deleted -> true
    number != here.number -> number > here.number
    else -> phone > here.phone
}

/**
 * The number for a new change: the clock, unless a number at least as high has been seen, and then
 * the next one after it. So a change made after seeing another always wins over it, whatever the
 * clocks say.
 */
fun nextNumber(now: Long, seen: Long): Long = maxOf(now, seen + 1)
