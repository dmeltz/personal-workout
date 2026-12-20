package com.dmeltz.personalworkout.core

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreTest {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())
    private val monday: Day = LocalDate.of(2026, 11, 2).toEpochDay()

    private fun ex(id: String) = library.exercise(id)!!

    @Test fun libraryIsComplete() {
        assertTrue(library.exercises.size >= 15)
        for (g in Group.entries) assertTrue(library.inGroup(g).isNotEmpty(), "no exercises for $g")
        for (e in library.exercises) {
            assertNotNull(Figures.all[e.figure], "${e.id} has no figure ${e.figure}")
            assertTrue(e.cues.size >= 2, "${e.id} needs form cues")
            assertTrue(e.primary.isNotEmpty(), "${e.id} needs its main muscles")
            assertTrue(e.variations.all { it.how.isNotBlank() }, "${e.id} has a variation without a description")
        }
        val covered = library.exercises.flatMap { it.primary }.toSet()
        assertEquals(Muscle.entries.toSet(), covered, "every muscle on the map is some exercise's main target")
        assertTrue(library.warmup.isNotEmpty())
        for (m in library.warmup) assertNotNull(m.figure?.let { Figures.all[it] }, "warm-up ${m.name} has no figure")
        assertTrue(library.yoga.isNotEmpty())
        for (m in library.yoga) {
            assertNotNull(m.figure?.let { Figures.all[it] }, "yoga ${m.name} has no figure")
            assertNotNull(m.cue, "yoga ${m.name} has no cue")
        }
        for (e in library.exercises) assertEquals(2, Figures.views(e.figure).size, "${e.id} has two views")
        for (e in library.exercises) for (i in e.variations.indices) {
            assertNotNull(e.variations[i].figure, "${e.id} variation ${i + 1} has its own figure")
            assertEquals(2, Figures.views(e.figureAt(i)).size, "${e.id} variation ${i + 1}: ${e.figureAt(i)} has two views")
            // Daniel, 2026-12-14: every exercise links a YouTube video that shows it.
            assertNotNull(e.variations[i].videoUrl, "${e.id} variation ${i + 1} has a video")
        }
        for ((name, f) in Figures.all) {
            assertTrue(f.frames.isNotEmpty(), name)
            for (p in f.frames) assertEquals(Pose.JOINTS * 3, p.points.size, name)
            for (pr in f.props) if (pr is Prop.Tether) assertTrue(pr.joint in 0 until Pose.JOINTS)
        }
        assertTrue(library.safety.any { "hurt" in it })
    }

    @Test fun weekdays() {
        assertEquals(1, weekday(monday))
        assertEquals(6, weekday(monday + 5))
        assertEquals(7, weekday(monday + 6))
    }

    @Test fun easyMovesUpAndThenToTheNextVariation() {
        val pushup = ex("PUSHUP")
        var s = Progression.initial(pushup, monday)
        assertEquals(1, s.variation)
        assertEquals(6, s.target)
        s = Progression.apply(pushup, s, listOf(6, 6), Effort.EASY, monday)
        assertEquals(8, s.target)
        // OK keeps the target until the 5th OK in a row (Daniel, 2026-12-17).
        for (i in 1..4) {
            s = Progression.apply(pushup, s, listOf(8, 8), Effort.OK, monday + i)
            assertEquals(8, s.target)
            assertEquals(i, s.oks)
        }
        s = Progression.apply(pushup, s, listOf(8, 8), Effort.OK, monday + 5)
        assertEquals(9, s.target)
        assertEquals(0, s.oks)
        s = s.copy(target = 15)
        s = Progression.apply(pushup, s, listOf(15, 15), Effort.EASY, monday + 2)
        assertEquals(2, s.variation)
        assertEquals(pushup.variation(2).min, s.target)
    }

    @Test fun hardHoldsAndMissesComeDown() {
        val squat = ex("SQUAT")
        val s = Progression.initial(squat, monday).copy(target = 18)
        assertEquals(18, Progression.apply(squat, s, listOf(18, 18), Effort.HARD, monday).target)
        assertEquals(15, Progression.apply(squat, s, listOf(18, 15), Effort.HARD, monday).target)
        val twice = Progression.apply(squat, s.copy(struggles = 1), listOf(18, 18), Effort.HARD, monday)
        assertEquals(17, twice.target)
    }

    @Test fun skipsEaseOffAndASecondOneDropsAVariation() {
        val pullup = ex("PULLUP")
        var s = Progression.initial(pullup, monday)
        assertEquals("Negative pull-up", pullup.variation(s.variation).name)
        // One skip at the bottom of the range: the target stays at the bottom, the variation stays.
        s = Progression.apply(pullup, s, emptyList(), Effort.SKIPPED, monday)
        assertEquals(1, s.variation)
        assertEquals(pullup.variation(1).min, s.target)
        assertEquals(1, s.struggles)
        // A second skip in a row steps back a variation.
        s = Progression.apply(pullup, s, emptyList(), Effort.SKIPPED, monday + 1)
        assertEquals(0, s.variation)
        assertTrue(s.target in pullup.variation(0).min..pullup.variation(0).max)
    }

    @Test fun aSkipIsNotWork() {
        val pullup = ex("PULLUP")
        val s = Progression.initial(pullup, monday).copy(lastDone = monday)
        assertEquals(monday, Progression.apply(pullup, s, emptyList(), Effort.SKIPPED, monday + 2).lastDone)
        assertEquals(monday + 2, Progression.apply(pullup, s, listOf(5, 5), Effort.OK, monday + 2).lastDone)
    }

    @Test fun twoHardInARowStayInTheRange() {
        val bridge = ex("GLUTE_BRIDGE")
        val v = bridge.variation(1)
        val s = Progression.initial(bridge, monday).copy(variation = 1, target = v.min, struggles = 1)
        val next = Progression.apply(bridge, s, listOf(v.min, v.min), Effort.HARD, monday)
        assertEquals(1, next.variation)
        assertEquals(v.min, next.target)
    }

    @Test fun topOfTheLadderHoldsTwoSets() {
        val calf = ex("CALF_RAISE")
        val top = calf.variations.lastIndex
        val max = calf.variation(top).max
        val s = Progression.initial(calf, monday).copy(variation = top, target = max)
        val next = Progression.apply(calf, s, listOf(max + 3, max + 3), Effort.EASY, monday)
        assertEquals(top, next.variation)
        assertEquals(calf.sets, next.sets, "sets never change")
        assertEquals(max, next.target, "the target stops at the top of the range")
        assertTrue(Progression.atTop(calf, next))
        assertFalse(Progression.atTop(calf, next.copy(target = max - 1)))
    }

    @Test fun savedSetsGoBackToTheUsual() {
        val old = AppState(
            version = 1,
            exercises = mapOf("CALF_RAISE" to ExerciseState(variation = 2, target = 15, sets = 3, introducedOn = 1)),
            startLevels = mapOf("PULLUP" to StartLevel(1, 5, 3)),
        )
        val new = Migrations.run(library, old)
        assertEquals(2, new.exerciseState("CALF_RAISE")!!.sets)
        assertEquals(2, new.startLevels["PULLUP"]!!.sets)
        assertEquals(new, Migrations.run(library, new))
    }

    @Test fun levelGrowsWithProgress() {
        val pushup = ex("PUSHUP")
        val a = Progression.initial(pushup, monday)
        assertEquals(2.0, Progression.level(pushup, a))
        assertEquals(2.5, Progression.level(pushup, a.copy(target = (6 + 15) / 2 + 1)), 0.1)
        assertEquals(3.0, Progression.level(pushup, a.copy(variation = 2, target = pushup.variation(2).min)))
        assertEquals(2.0, Progression.level(pushup, a.copy(sets = 3)), 1e-9, "sets don't count in the level")
    }

    @Test fun restDaysDontBreakTheStreak() {
        // Saturday as a rest day.
        val state = AppState(sessionDays = listOf(monday + 3, monday + 4, monday + 6), restWeekdays = listOf(6))
        assertEquals(3, state.streak(monday + 6))
        // Monday not done yet: the streak still stands.
        assertEquals(3, state.streak(monday + 7))
        // Missing Monday breaks it by Tuesday.
        assertEquals(0, state.streak(monday + 8))
    }

    @Test fun everyDayMigrationKeepsTheStreak() {
        // Sessions Monday to Wednesday, weekly capoeira Thursday, a session Friday, weekly rest
        // Saturday, weekly capoeira Sunday, a session Monday: 7 days in a row (rest doesn't count).
        val old = AppState(
            version = 2,
            sessionDays = listOf(monday, monday + 1, monday + 2, monday + 4, monday + 7),
            capoeiraWeekdays = listOf(4, 7),
            restWeekdays = listOf(6),
        )
        val today = monday + 8
        assertEquals(7, old.streak(today - 1))
        val new = Migrations.run(library, old, today)
        assertEquals(emptyList(), new.capoeiraWeekdays)
        assertEquals(emptyList(), new.restWeekdays)
        assertEquals(old.streak(today - 1), new.streak(today - 1))
        assertEquals(listOf(monday + 3, monday + 6), new.capoeiraDays)
        // From now on every day counts: no session today and tomorrow breaks it.
        assertEquals(0, new.streak(today + 1))
        assertEquals(DayKind.NORMAL, SessionBuilder.dayKind(new, today + 3))
        assertEquals(DayKind.NORMAL, SessionBuilder.dayKind(new, today + 5))
    }

    @Test fun pastCapoeiraDaysStillCountForTheStreak() {
        val state = AppState(sessionDays = listOf(monday), capoeiraDays = listOf(monday + 1))
        assertEquals(2, state.streak(monday + 1))
        // Every day is a normal training day now.
        assertEquals(DayKind.NORMAL, SessionBuilder.dayKind(state, monday + 1))
    }

    @Test fun firstSessionStartsTheBasics() {
        val plan = SessionBuilder.build(library, AppState(), monday)
        assertTrue(plan.exerciseIds.size >= SessionBuilder.MIN_EXERCISES)
        assertTrue(plan.startIds.size >= 5)
        assertTrue(plan.minutes in 8..20, "first session takes ${plan.minutes} minutes")
        val groups = plan.exerciseIds.map { ex(it).group }
        assertTrue(groups.distinct().size >= 3)
    }

    @Test fun weekBalancesMuscleGroups() {
        var state = AppState()
        val counts = mutableMapOf<Group, Int>()
        for (d in 0 until 14) {
            val day = monday + d
            if (state.isRestDay(day)) continue
            val plan = SessionBuilder.build(library, state, day)
            state = Sessions.start(library, state, plan, day)
            for (id in plan.exerciseIds) {
                state = Sessions.log(state, ex(id), listOf(100, 100, 100), Effort.OK, day)
                counts[ex(id).group] = (counts[ex(id).group] ?: 0) + 1
            }
            state = Sessions.finish(library, state, day)
            // No strength exercise two days running (a stretch can be: it follows the muscles worked).
            fun strength(ids: List<String>) = ids.filter { ex(it).group.strength }.toSet()
            val yesterday = strength(plan.exerciseIds)
            val tomorrow = strength(SessionBuilder.build(library, state, day + 1).exerciseIds)
            if (!state.isRestDay(day + 1)) {
                assertEquals(emptySet(), yesterday intersect tomorrow, "on ${day} and ${day + 1}")
            }
        }
        for (g in listOf(Group.PUSH, Group.PULL, Group.LEGS, Group.CORE)) {
            assertTrue((counts[g] ?: 0) >= 4, "$g only ${counts[g]} times in two weeks")
        }
        assertTrue(state.exercises.size > library.exercises.count { it.intro == 1 }, "no new exercises in two weeks")
        // Every day is a training day.
        assertEquals(14, state.streak(monday + 13))
    }

    @Test fun sessionLogsAndFinishes() {
        val plan = SessionBuilder.build(library, AppState(), monday)
        var state = Sessions.start(library, AppState(), plan, monday)
        assertEquals(plan.exerciseIds.size, state.activeSession!!.plannedCount)
        for (id in plan.exerciseIds) state = Sessions.log(state, ex(id), listOf(5, 5), Effort.OK, monday)
        assertTrue(state.activeSession!!.finished)
        state = Sessions.settle(library, state)
        assertEquals(null, state.activeSession)
        assertEquals(listOf(monday), state.sessionDays)
        assertEquals(1, state.levelHistory.size)
        assertEquals(1, state.streak(monday))
    }

    @Test fun sessionKeepsWhatBackNeeds() {
        val plan = SessionBuilder.build(library, AppState(), monday)
        var state = Sessions.start(library, AppState(), plan, monday)
        val first = ex(plan.exerciseIds.first())
        val before = state.exerciseState(first.id)!!
        val groupBefore = state.groupLastTrained[first.group.name]
        state = Sessions.log(state, first, listOf(5, 5), Effort.OK, monday)
        val u = state.activeSession!!.logged(first.id)!!
        assertEquals(before, u.before)
        assertEquals(groupBefore, u.groupDayBefore)
        assertEquals(Effort.OK, u.effort)
    }

    /** Logs the exercise on screen in full, at its target. */
    private fun doIt(state: AppState, day: Day, effort: Effort = Effort.OK): AppState {
        val e = ex(state.activeSession!!.next()!!)
        val es = state.activeSession!!.logged(e.id)?.before ?: state.exerciseState(e.id)!!
        return Sessions.log(state, e, List(es.sets) { es.target }, effort, day)
    }

    @Test fun jumpAheadThenBackToTheStartThenFinish() {
        // A few sessions in, so the plan has several exercises and some history.
        var base = AppState()
        var day = monday
        repeat(4) {
            val p = SessionBuilder.build(library, base, day)
            base = Sessions.warmupDone(Sessions.start(library, base, p, day))
            while (!base.activeSession!!.finished) base = doIt(base, day)
            base = Sessions.finish(library, base, day)
            day++
        }
        val plan = SessionBuilder.build(library, base, day)
        val n = plan.exerciseIds.size
        assertTrue(n >= 4, "plan has $n exercises")
        val started = Sessions.warmupDone(Sessions.start(library, base, plan, day), now = 100L)

        // The reference: the same workout done straight through.
        var straight = started
        while (!straight.activeSession!!.finished) straight = doIt(straight, day)

        var state = started
        fun session() = state.activeSession!!
        // Next three times: each is skipped, like "Skip / couldn't do it".
        repeat(3) { k ->
            state = Sessions.next(state, ex(session().next()!!), day)
            assertEquals(k + 1, session().position)
            assertEquals(k + 1, session().doneCount)
            assertEquals(k + 1, session().skipped)
        }
        // Back three times: to the first exercise. Nothing logged changes.
        repeat(3) { k ->
            state = Sessions.back(state)
            assertEquals(2 - k, session().position)
            assertEquals(3, session().doneCount)
        }
        assertEquals(plan.exerciseIds.first(), session().next())
        // Back on the first exercise does nothing.
        assertEquals(state, Sessions.back(state))
        // Now done properly from the start: each skipped log is replaced, and the done count only
        // grows for exercises not logged before.
        for (k in 0 until n) {
            state = doIt(state, day)
            assertEquals(k + 1, session().position)
            assertEquals(maxOf(3, k + 1), session().doneCount)
        }
        assertTrue(session().finished)
        assertEquals(0, session().skipped)
        assertEquals(n, session().undo.size)
        // The same result as doing it straight through: progress, muscle groups and counts.
        assertEquals(straight.exercises, state.exercises)
        assertEquals(straight.groupLastTrained, state.groupLastTrained)
        assertEquals(straight.activeSession, session())
    }

    @Test fun restartUndoesTheWholeWorkoutAndTheClock() {
        var base = AppState()
        var day = monday
        repeat(3) {
            val p = SessionBuilder.build(library, base, day)
            base = Sessions.warmupDone(Sessions.start(library, base, p, day))
            while (!base.activeSession!!.finished) base = doIt(base, day)
            base = Sessions.finish(library, base, day)
            day++
        }
        val plan = SessionBuilder.build(library, base, day)
        val started = Sessions.warmupDone(Sessions.start(library, base, plan, day), now = 100L)
        var state = started
        state = doIt(state, day, Effort.EASY)
        state = Sessions.next(state, ex(state.activeSession!!.next()!!), day)
        state = doIt(state, day, Effort.HARD)
        state = Sessions.back(state)
        state = Sessions.restart(state)
        val s = state.activeSession!!
        assertEquals(0, s.position)
        assertEquals(false, s.warmupDone)
        assertEquals(0L, s.startedAt)
        assertEquals(0, s.doneCount)
        assertEquals(listOf(0, 0, 0), listOf(s.easy, s.hard, s.skipped))
        // Everything is as it was when the workout started.
        assertEquals(started.exercises, state.exercises)
        assertEquals(started.groupLastTrained, state.groupLastTrained)
        assertEquals(started.activeSession!!.copy(warmupDone = false, startedAt = 0), s)
    }

    @Test fun nextKeepsAnExerciseAlreadyDone() {
        val plan = SessionBuilder.build(library, AppState(), monday)
        var state = Sessions.warmupDone(Sessions.start(library, AppState(), plan, monday))
        state = doIt(state, monday, Effort.EASY)
        val done = state.exercises
        state = Sessions.back(state)
        state = Sessions.next(state, ex(state.activeSession!!.next()!!), monday)
        assertEquals(done, state.exercises)
        assertEquals(1, state.activeSession!!.position)
        assertEquals(1, state.activeSession!!.easy)
        assertEquals(0, state.activeSession!!.skipped)
    }

    @Test fun loggedExerciseCanBeCorrected() {
        val plan = SessionBuilder.build(library, AppState(), monday)
        var state = Sessions.start(library, AppState(), plan, monday)
        // The timer waits until the workout begins.
        assertEquals(0L, state.activeSession!!.startedAt)
        state = Sessions.begin(state, now = 1234L)
        assertEquals(1234L, state.activeSession!!.startedAt)
        assertEquals(1234L, Sessions.warmupDone(Sessions.begin(state, now = 2000L), now = 3000L).activeSession!!.startedAt)
        val first = ex(plan.exerciseIds.first())
        val before = state.exerciseState(first.id)!!
        val groupBefore = state.groupLastTrained[first.group.name]
        // Logged as skipped by mistake, then the rest of the session.
        state = Sessions.log(state, first, emptyList(), Effort.SKIPPED, monday)
        for (id in plan.exerciseIds.drop(1)) state = Sessions.log(state, ex(id), listOf(5, 5), Effort.OK, monday)
        state = Sessions.settle(library, state)
        val levelBefore = state.levelHistory.single().overall
        val others = plan.exerciseIds.drop(1).any { ex(it).group == first.group }
        // Corrected to an easy full session: the same result as logging it right the first time.
        val sets = List(before.sets) { before.target }
        state = Sessions.correct(library, state, first, before, groupBefore, others, sets, Effort.EASY, monday)
        assertEquals(Progression.apply(first, before, sets, Effort.EASY, monday), state.exerciseState(first.id))
        assertEquals(monday, state.groupLastTrained[first.group.name])
        assertEquals(1, state.levelHistory.size)
        assertTrue(state.levelHistory.single().overall >= levelBefore)
        // And back to skipped: the group no longer counts as trained.
        state = Sessions.correct(library, state, first, before, groupBefore, others, emptyList(), Effort.SKIPPED, monday)
        assertEquals(if (others) monday else groupBefore, state.groupLastTrained[first.group.name])
    }
}

class LevelsTest {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())
    private val day = 20000L

    @Test fun setLevelsMoveStartedAndSetStartsForTheRest() {
        val push = library.exercise("PUSHUP")!!
        val pull = library.exercise("PULLUP")!!
        var state = AppState(exercises = mapOf("PUSHUP" to Progression.initial(push, day).copy(struggles = 2)))
        state = Levels.set(library, state, mapOf(
            "PUSHUP" to StartLevel(variation = 2, target = 10, sets = 3),
            "PULLUP" to StartLevel(variation = 2, target = 99, sets = 2),
        ), day)
        val p = state.exerciseState("PUSHUP")!!
        assertEquals(listOf(2, 10, 2, 0), listOf(p.variation, p.target, p.sets, p.struggles))
        assertEquals(null, state.exerciseState("PULLUP"), "setting a level doesn't start an exercise")
        assertEquals(StartLevel(2, pull.variation(2).max, 2), state.startLevels["PULLUP"], "the target is kept inside the range")
        assertEquals(day, state.levelHistory.single().day)
        // When the pull-up starts, it starts there.
        val started = state.initialState(pull, day + 5)
        assertEquals(listOf(2, pull.variation(2).max, 2), listOf(started.variation, started.target, started.sets))
        assertEquals(StartLevel(2, pull.variation(2).max, 2), Levels.current(state, pull, day))
    }
}

class BodyTest {
    @Test fun weighInIsWeekly() {
        var s = AppState()
        assertTrue(s.weighInDue(100))
        s = Body.snooze(s, 100)
        assertFalse(s.weighInDue(100))
        assertTrue(s.weighInDue(101))
        s = Body.logWeight(s, 101, 76.0)
        assertFalse(s.weighInDue(107))
        assertTrue(s.weighInDue(108))
        s = Body.logWeight(Body.logWeight(s, 108, 76.6), 108, 76.4)
        assertEquals(2, s.weights.size)
        assertEquals(0.4, Body.change(s, 108, 7)!!, 1e-9)
    }
}

class MuscleTest {
    private val lib = LibraryParser.parse(java.io.File("../app/src/main/assets/exercises.txt").readText())

    @Test
    fun muscleStatus() {
        val push = lib.exercise("PUSHUP")!!
        var state = AppState(exercises = mapOf("PUSHUP" to Progression.initial(push, 100)))
        kotlin.test.assertNotNull(Progression.muscleLevel(lib, state, Muscle.CHEST))
        kotlin.test.assertNull(Progression.muscleLevel(lib, state, Muscle.QUADS))
        kotlin.test.assertNull(Progression.muscleLastWorked(lib, state, Muscle.ABS))
        state = state.copy(exercises = mapOf("PUSHUP" to Progression.initial(push, 100).copy(lastDone = 105)))
        kotlin.test.assertEquals(105L, Progression.muscleLastWorked(lib, state, Muscle.CHEST))
        // Only main work counts, as in the planner: abs only help in a push-up.
        kotlin.test.assertNull(Progression.muscleLastWorked(lib, state, Muscle.ABS))
        val m = Progression.musclesOf(listOf(push, lib.exercise("PLANK")!!))
        kotlin.test.assertEquals(true, m[Muscle.ABS])
        kotlin.test.assertEquals(true, m[Muscle.CHEST])
        kotlin.test.assertEquals(false, m[Muscle.OBLIQUES])
    }
}

class SidesTest {
    private val lib = LibraryParser.parse(java.io.File("../app/src/main/assets/exercises.txt").readText())

    @Test
    fun sidesAreExplicit() {
        val bug = lib.exercise("DEAD_BUG")!!
        assertEquals(Sides.ALTERNATE, bug.sidesAt(0))
        assertEquals("4 reps per side", bug.amount(0, 4))
        kotlin.test.assertTrue("8 reps in total" in bug.sidesHow(0, 4)!!)
        val push = lib.exercise("PUSHUP")!!
        assertEquals(Sides.NONE, push.sidesAt(1))
        assertEquals(Sides.ALTERNATE, push.sidesAt(push.variations.indexOfFirst { it.name.startsWith("Archer") }))
        kotlin.test.assertNull(push.sidesHow(1, 10))
        assertEquals(Sides.NONE, lib.exercise("BIRD_DOG")!!.sidesAt(2), "superman lifts both sides at once")
        assertEquals(Sides.EACH, lib.exercise("SIDE_PLANK")!!.sidesAt(0))
        // No variation text still says how to count sides: the app explains it from the sides field.
        for (e in lib.exercises) for (v in e.variations) {
            kotlin.test.assertFalse("count each" in v.how.lowercase(), "${e.id} ${v.name}")
            kotlin.test.assertFalse("each side is one rep" in e.cuesAt(e.variations.indexOf(v)).joinToString().lowercase(), e.id)
        }
    }

    @Test
    fun oldAlternatingTargetsHalve() {
        val bug = lib.exercise("DEAD_BUG")!!
        val old = AppState(exercises = mapOf(
            "DEAD_BUG" to ExerciseState(variation = 0, target = 11, sets = 2, introducedOn = 1),
            "SQUAT" to ExerciseState(variation = 1, target = 14, sets = 2, introducedOn = 1),
        ))
        val new = Migrations.run(lib, old)
        assertEquals(6, new.exerciseState("DEAD_BUG")!!.target)
        assertEquals(14, new.exerciseState("SQUAT")!!.target)
        assertEquals(Migrations.CURRENT, new.version)
        assertEquals(new, Migrations.run(lib, new), "running it again changes nothing")
        kotlin.test.assertTrue(bug.variations.all { it.min >= 3 })
    }
}

class YogaTest {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())

    @Test
    fun yogaFlowRepeatsEveryDay() {
        val flow = library.yogaFor(20_000L)
        assertEquals(List(Library.YOGA_ROUNDS) { listOf("YG_SUN", "YG_DOG", "YG_COBRA") }.flatten(), flow.map { it.figure })
        assertEquals(flow, library.yogaFor(20_001L))
        assertEquals(library.warmup + flow, library.warmupFor(20_000L))
    }

    @Test fun videoLinksAreYouTubeIds() {
        val v = library.exercises.first { it.id == "PUSHUP" }.variation(1)
        assertEquals("https://www.youtube.com/watch?v=zF0jbubK_jU", v.videoUrl)
        val text = "@exercise X\ntitle: X\ngroup: push\nmeasure: reps\nsets: 2\nrest: 60\nfigure: PUSHUP\nmuscles: chest |\n" +
            "variation: X | 5-10 | How.\n"
        assertNull(LibraryParser.parse(text).exercises.single().variations.single().videoUrl)
        assertFails { LibraryParser.parse(text + "video: https://youtu.be/zF0jbubK_jU\n") }
    }
}
