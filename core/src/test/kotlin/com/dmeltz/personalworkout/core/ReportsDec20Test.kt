package com.dmeltz.personalworkout.core

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Daniel's reports of 15-20 Dec 2026. */
class ReportsDec20Test {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())
    private val monday: Day = LocalDate.of(2026, 12, 14).toEpochDay()
    private fun ex(id: String) = library.exercise(id)!!

    private fun record(e: Exercise, before: ExerciseState, after: ExerciseState, done: List<Int>, effort: Effort, ts: Long) =
        WorkoutRecord(
            timestamp = ts, day = monday + ts, session = ts.toInt(), exerciseId = e.id, exercise = e.title, group = e.group,
            variationIndex = before.variation, variation = e.variation(before.variation).name, measure = e.measure,
            target = before.target, setsPlanned = before.sets, done = done, effort = effort,
            levelBefore = Progression.level(e, before), levelAfter = Progression.level(e, after),
            nextVariation = e.variation(after.variation).name, nextTarget = after.target, nextSets = after.sets,
        )

    @Test fun onlyTheFifthOkInARowRaisesTheTarget() {
        val squat = ex("SQUAT")
        var s = Progression.initial(squat, monday)
        val start = s.target
        repeat(4) { s = Progression.apply(squat, s, listOf(start, start), Effort.OK, monday) }
        assertEquals(start, s.target)
        assertEquals(4, s.oks)
        // Hard starts the count again.
        s = Progression.apply(squat, s, listOf(start, start), Effort.HARD, monday)
        assertEquals(0, s.oks)
        repeat(5) { s = Progression.apply(squat, s, listOf(start, start), Effort.OK, monday) }
        assertEquals(start + 1, s.target)
        assertEquals(0, s.oks)
        // Easy still moves up at once.
        val easy = Progression.apply(squat, s, listOf(s.target, s.target), Effort.EASY, monday)
        assertEquals(s.target + 2, easy.target)
    }

    @Test fun anOkAtTheTopOfARangeNoLongerMovesToTheNextVariation() {
        val squat = ex("SQUAT")
        val top = squat.variation(1).max
        val s = ExerciseState(variation = 1, target = top, sets = 2, introducedOn = monday)
        val after = Progression.apply(squat, s, listOf(top, top), Effort.OK, monday)
        assertEquals(1, after.variation)
        assertEquals(top, after.target)
        assertTrue("1 of 5" in Mascot.logged(squat, s, after, Effort.OK, 1))
    }

    @Test fun correctingALogRebuildsTheOkCount() {
        val e = ex("SQUAT")
        var s = Progression.initial(e, monday)
        val records = mutableListOf<WorkoutRecord>()
        for (i in 1L..3L) {
            val after = Progression.apply(e, s, listOf(s.target, s.target), Effort.OK, monday + i)
            records += record(e, s, after, listOf(s.target, s.target), Effort.OK, i)
            s = after
        }
        assertEquals(3, s.oks)
        assertEquals(2, History.okStreak(records.dropLast(1)))
        // The third log was really easy: the count is gone and the target goes up.
        val state = AppState(exercises = mapOf(e.id to s))
        val (edited, _) = History.edit(library, state, records, records.last(), listOf(s.target, s.target), Effort.EASY)
        assertEquals(0, edited.exerciseState(e.id)!!.oks)
        assertEquals(s.target + 2, edited.exerciseState(e.id)!!.target)
        // Corrected back to OK, the count is 3 again.
        val (back, _) = History.edit(library, state, records, records.last(), listOf(s.target, s.target), Effort.OK)
        assertEquals(3, back.exerciseState(e.id)!!.oks)
    }

    @Test fun calfRaisesAreCounted() {
        for (v in ex("CALF_RAISE").variations) assertEquals(4, Tempo.repSeconds(v.tempo), v.name)
    }
}
