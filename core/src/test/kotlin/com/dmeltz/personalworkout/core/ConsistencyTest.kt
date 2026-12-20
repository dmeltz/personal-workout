package com.dmeltz.personalworkout.core

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The consistency review (2026-12-04): screens agree with each other and with the numbers. */
class ConsistencyTest {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())
    private val monday: Day = LocalDate.of(2026, 11, 2).toEpochDay()
    private fun ex(id: String) = library.exercise(id)!!

    @Test fun aMissedYesterdayIsNotDone() {
        // Trained on Monday, nothing on Tuesday: on Wednesday, yesterday is not "done".
        var state = AppState()
        val plan = SessionBuilder.build(library, state, monday)
        state = Sessions.warmupDone(Sessions.start(library, state, plan, monday), now = 1L)
        while (!state.activeSession!!.finished) {
            val e = ex(state.activeSession!!.next()!!)
            val es = state.exerciseState(e.id)!!
            state = Sessions.log(state, e, List(es.sets) { es.target }, Effort.OK, monday)
        }
        state = Sessions.finish(library, state, monday)
        val w = Planner.window(library, state, emptyList(), monday + 2)
        assertFalse(w[0].done)
        assertTrue(w[0].items.isEmpty())
    }

    @Test fun coverageCountsTheFewestTimesInTenDays() {
        val push = ex("PUSHUP")
        fun day(d: Long, vararg ids: String) = Planner.DayPlan(d, DayKind.NORMAL, ids.map { Planner.Item(it, 0, 2, 8, false) }, 0)
        // Chest on days 0, 3, 6 and 10 of 11: the first ten days have 3, the last ten have 3.
        val plan = (0L until 11L).map { d -> if (d in setOf(0L, 3L, 6L, 10L)) day(d, push.id) else day(d) }
        assertEquals(3, Planner.coverage(library, plan).getValue(Muscle.CHEST))
        // Without day 0, the first ten days have only 2.
        val fewer = plan.mapIndexed { i, d -> if (i == 0) day(0) else d }
        assertEquals(2, Planner.coverage(library, fewer).getValue(Muscle.CHEST))
        // Stretches don't count.
        val stretch = library.inGroup(Group.FLEXIBILITY).first()
        val stretched = (0L until 11L).map { day(it, stretch.id) }
        assertTrue(stretch.primary.all { Planner.coverage(library, stretched).getValue(it) == 0 })
    }

    @Test fun aSingleHoldIsNeverOneSets() {
        val stretch = library.inGroup(Group.FLEXIBILITY).first { it.sets == 1 && it.perSide(0) }
        assertEquals("Hold 40 s per side", stretch.dose(0, 1, 40))
        assertEquals("Hold 40 s per side", stretch.doseSpoken(0, 1, 40))
        assertEquals("One hold", stretch.setsNote)
        val push = ex("PUSHUP")
        assertEquals("2 × 8 reps", push.dose(0, 2, 8))
        assertEquals("2 sets of 8 reps", push.doseSpoken(0, 2, 8))
        assertEquals("Always 2 sets", push.setsNote)
    }

    @Test fun pipNeverSaysUpWhenTheTargetWentDown() {
        val squat = ex("SQUAT")
        val before = ExerciseState(variation = 1, target = 18, sets = 2, introducedOn = monday)
        // OK, but the target was missed: the next target is what was done, lower.
        val after = Progression.apply(squat, before, listOf(15, 14), Effort.OK, monday)
        assertTrue(after.target < before.target)
        val said = Mascot.logged(squat, before, after, Effort.OK, 1)
        assertFalse("up" in said, said)
        assertTrue("matches what you did" in said, said)
        // Hard and hit: the same target, said so.
        val held = Progression.apply(squat, before, listOf(18, 18), Effort.HARD, monday)
        assertEquals(before.target, held.target)
        assertTrue("ame target" in Mascot.logged(squat, before, held, Effort.HARD, 1) || "hold here" in Mascot.logged(squat, before, held, Effort.HARD, 1))
    }

    @Test fun theTopOfTheLadderIsSaidAfterTheLog() {
        val bug = ex("DEAD_BUG")
        val top = bug.variations.lastIndex
        val before = ExerciseState(variation = top, target = bug.variation(top).max, sets = 2, introducedOn = monday)
        val after = Progression.apply(bug, before, listOf(10, 10), Effort.EASY, monday)
        assertTrue(Progression.atTop(bug, after))
        assertTrue("top of" in Mascot.logged(bug, before, after, Effort.EASY, 1))
    }

    @Test fun whyTodaySaysWhenTheLevelWasSetByHand() {
        val squat = ex("SQUAT")
        // The 5th OK in a row: the target goes up.
        val before = ExerciseState(variation = 1, target = 12, sets = 2, introducedOn = monday, oks = 4)
        val after = Progression.apply(squat, before, listOf(12, 12), Effort.OK, monday)
        val r = WorkoutRecord(
            timestamp = 1, day = monday, session = 1, exerciseId = squat.id, exercise = squat.title, group = squat.group,
            variationIndex = 1, variation = squat.variation(1).name, measure = squat.measure, target = 12, setsPlanned = 2,
            done = listOf(12, 12), effort = Effort.OK, levelBefore = 0.0, levelAfter = 0.0,
            nextVariation = squat.variation(after.variation).name, nextTarget = after.target, nextSets = 2,
        )
        assertTrue("goes up" in Mascot.whyToday(squat, r, after))
        assertTrue("by hand" in Mascot.whyToday(squat, r, after.copy(target = after.target + 3)))
        // OK but missed: today is lower, and it isn't called "a step up".
        val missed = r.copy(done = listOf(9, 9), nextTarget = 9)
        val why = Mascot.whyToday(squat, missed, before.copy(target = 9))
        assertFalse("up" in why, why)
    }

    @Test fun homeAndWorkoutShowTheSameLength() {
        val state = AppState()
        val plan = SessionBuilder.build(library, state, monday)
        val exercises = plan.exerciseIds.map { ex(it) }
        val warmup = library.warmupFor(monday).sumOf { it.seconds }
        assertEquals(plan.seconds, SessionBuilder.totalSeconds(library, state, exercises, monday))
        assertTrue(plan.seconds >= warmup + exercises.size * 30, "the estimate includes the whole warm-up")
    }

    @Test fun correctingInPastWorkoutsRedoesTheDaysLevelPoint() {
        val e = ex("PUSHUP")
        val before = AppState().initialState(e, monday).copy(oks = Progression.OKS_TO_RAISE - 1)
        val after = Progression.apply(e, before, List(before.sets) { before.target }, Effort.OK, monday)
        val r = WorkoutRecord(
            timestamp = 1, day = monday, session = 1, exerciseId = e.id, exercise = e.title, group = e.group,
            variationIndex = before.variation, variation = e.variation(before.variation).name, measure = e.measure,
            target = before.target, setsPlanned = before.sets, done = List(before.sets) { before.target }, effort = Effort.OK,
            levelBefore = Progression.level(e, before), levelAfter = Progression.level(e, after),
            nextVariation = e.variation(after.variation).name, nextTarget = after.target, nextSets = after.sets,
        )
        var state = AppState(exercises = mapOf(e.id to after), sessionDays = listOf(monday), sessionsCompleted = 1,
            groupLastTrained = mapOf(e.group.name to monday))
        state = state.copy(levelHistory = listOf(Progression.levelPoint(library, state, monday)!!))
        val (edited, _) = History.edit(library, state, listOf(r), r, emptyList(), Effort.SKIPPED)
        val point = edited.levelHistory.single()
        assertEquals(Progression.overallLevel(library, edited), point.overall)
        assertTrue(point.overall < state.levelHistory.single().overall)
        // Its only log of the group is now a skip, so the group wasn't trained that day.
        assertEquals(null, edited.groupLastTrained[e.group.name])
    }
}
