package com.dmeltz.personalworkout.core

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fixes from Daniel's in-app reports of 6 to 9 Dec 2026. */
class DecemberReportsTest {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())
    private fun ex(id: String) = library.exercise(id)!!
    private val monday: Day = LocalDate.of(2026, 11, 2).toEpochDay()

    private fun touches(st: Exercise, worked: List<Exercise>): Boolean {
        val warm = worked.flatMap { it.primary + it.secondary }.toSet()
        return (st.primary + st.secondary).any { it in warm }
    }

    @Test fun stretchesOnlyWarmMuscles() {
        // A workout of only calf raises: both stretches must stretch something the calf raises warmed.
        for (ids in listOf(listOf("CALF_RAISE"), listOf("PUSHUP", "CALF_RAISE", "PLANK", "HANDSTAND"), listOf("PULLUP"), listOf("SQUAT"))) {
            val worked = ids.map(::ex)
            val cooldown = SessionBuilder.cooldown(library, AppState(), worked, monday)
            assertEquals(2, cooldown.size, ids.toString())
            for (st in cooldown) assertTrue(touches(st, worked), "${st.id} after $ids stretches a cold muscle")
        }
    }

    @Test fun plannedStretchesAreWarm() {
        for (d in Planner.nextDays(library, AppState(), monday, 40)) {
            val worked = d.items.map { ex(it.exerciseId) }.filter { it.group.strength }
            for (st in d.items.map { ex(it.exerciseId) }.filter { it.group == Group.FLEXIBILITY }) {
                assertTrue(touches(st, worked), "day ${d.day - monday}: ${st.id} after ${worked.map { it.id }}")
            }
        }
    }

    @Test fun sameMuscleNeverBackToBack() {
        // Daniel (14 Dec): a muscle worked twice in one workout is fine, but not by two exercises in a row.
        val plan = Planner.nextDays(library, AppState(), monday, 60)
        for (d in plan) {
            val strength = d.items.map { ex(it.exerciseId) }.filter { it.group.strength }
            val clash = strength.zipWithNext().firstOrNull { (a, b) -> a.primary.any { it in b.primary } }
            assertEquals(null, clash, "day ${d.day - monday}: ${strength.map { it.id }}")
        }
        // A list with no order that avoids it still gets one where fewest pairs touch.
        val order = SessionBuilder.order(listOf(ex("PULLUP"), ex("CHINUP"), ex("PUSHUP")))
        assertEquals(listOf("PULLUP", "PUSHUP", "CHINUP"), order.map { it.id })
    }
}
