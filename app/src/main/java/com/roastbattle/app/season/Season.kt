package com.roastbattle.app.season

import java.time.LocalDate

/**
 * Holiday seasons the app dresses up for. Date-based, so they switch on and off without an update.
 * Christmas: 15–26 December. New Year: 27 December – 2 January.
 */
enum class Season {
    CHRISTMAS,
    NEW_YEAR;

    companion object {
        fun at(date: LocalDate): Season? {
            val m = date.monthValue
            val d = date.dayOfMonth
            return when {
                m == 12 && d in 15..26 -> CHRISTMAS
                (m == 12 && d >= 27) || (m == 1 && d <= 2) -> NEW_YEAR
                else -> null
            }
        }

        fun current(): Season? = at(LocalDate.now())
    }
}
