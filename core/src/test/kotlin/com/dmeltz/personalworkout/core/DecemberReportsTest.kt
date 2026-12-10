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

    @Test fun sameMuscleRarelyHardTwice() {
        // Daniel (9 Dec): push-ups and a handstand in one workout both worked his shoulders and triceps
        // hard. Over two months, days where a muscle is mainly worked by two exercises were 42 of 60 before
        // the fix. Some stay (bird dog is the only lower-back exercise and also works the glutes, like squats).
        val plan = Planner.nextDays(library, AppState(), monday, 60)
        val doubled = plan.count { d ->
            val primaries = d.items.map { ex(it.exerciseId) }.filter { it.group.strength }.flatMap { it.primary }
            primaries.size != primaries.toSet().size
        }
        println("days with a muscle worked hard twice: $doubled of ${plan.size}")
        assertTrue(doubled <= plan.size / 3, "$doubled of ${plan.size} days work a muscle hard twice")
    }
}
