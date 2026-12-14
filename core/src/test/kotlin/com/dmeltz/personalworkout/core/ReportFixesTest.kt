package com.dmeltz.personalworkout.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Fixes from Daniel's in-app reports of 24 Nov to 4 Dec 2026. */
class ReportFixesTest {
    private val library = LibraryParser.parse(File("../app/src/main/assets/exercises.txt").readText())
    private fun ex(id: String) = library.exercise(id)!!

    @Test fun supermanHasItsOwnCues() {
        val bird = ex("BIRD_DOG")
        val superman = bird.variations.indexOfFirst { it.name == "Superman" }
        assertFalse(bird.cuesAt(superman).any { "hands and knees" in it }, "Superman shows bird dog cues")
        assertTrue(bird.cuesAt(superman).any { "face down" in it })
        // The other variations still get the exercise's cues.
        assertTrue(bird.cuesAt(0).any { "hands and knees" in it })
        val tuck = ex("KNEE_RAISE")
        assertFalse(tuck.cuesAt(0).any { "Hang" in it }, "lying knee tuck shows hanging cues")
        assertTrue(tuck.cuesAt(1).any { "Hang" in it })
        assertFalse(ex("BEAR_CRAWL").cuesAt(0).any { "Move the opposite hand" in it }, "bear hold says to move")
    }

    @Test fun skipsDontDropBelowTheEasiestRange() {
        val bear = ex("BEAR_CRAWL")
        var s = Progression.initial(bear, 0).copy(variation = 0, target = 15)
        s = Progression.apply(bear, s, emptyList(), Effort.SKIPPED, 1)
        s = Progression.apply(bear, s, emptyList(), Effort.SKIPPED, 2)
        assertEquals(15, s.target)
        // What was really done can still take it below the range.
        s = Progression.apply(bear, s, listOf(10, 8), Effort.HARD, 3)
        assertEquals(8, s.target)
        // And a skip from there doesn't push it lower still.
        s = Progression.apply(bear, s, emptyList(), Effort.SKIPPED, 4)
        assertEquals(8, s.target)
        // Above the easiest variation one skip stays in the range; a skip after a struggle steps back.
        val push = ex("PUSHUP")
        val low = Progression.initial(push, 0).copy(variation = 1, target = push.variation(1).min)
        assertEquals(1, Progression.apply(push, low, emptyList(), Effort.SKIPPED, 1).variation)
        assertEquals(0, Progression.apply(push, low.copy(struggles = 1), emptyList(), Effort.SKIPPED, 1).variation)
    }

    @Test fun slowVariationsAreCounted() {
        val slow = ex("PUSHUP").variations.first { it.name == "Slow push-up" }
        assertEquals(listOf(TempoPhase("Down", 3), TempoPhase("Hold", 1), TempoPhase("Up", 1)), slow.tempo)
        assertEquals(5, Tempo.repSeconds(slow.tempo))
        assertEquals(Tempo.Position(1, 0, 1), Tempo.at(slow.tempo, 0))
        assertEquals(Tempo.Position(1, 0, 3), Tempo.at(slow.tempo, 2))
        assertEquals(Tempo.Position(1, 1, 1), Tempo.at(slow.tempo, 3))
        assertEquals(Tempo.Position(2, 0, 1), Tempo.at(slow.tempo, 5))
        assertEquals(2, Tempo.repsDone(slow.tempo, 11))
        assertTrue(ex("PUSHUP").variations.first().tempo.isEmpty())
        // Every variation called slow has a count.
        for (e in library.exercises) for (v in e.variations) {
            if (e.measure == Measure.REPS && v.name.startsWith("Slow")) assertTrue(v.tempo.isNotEmpty(), "${v.name} has no tempo")
        }
    }

    @Test fun stretchesFollowTheMusclesWorked() {
        // Daniel's workout of 4 Dec: dead bug, plank, bear hold. A calf and a glute stretch came after it.
        val day = 20_791L
        val worked = listOf("DEAD_BUG", "PLANK", "BEAR_CRAWL").map(::ex)
        val cooldown = SessionBuilder.cooldown(library, AppState(), worked, day)
        assertEquals(2, cooldown.size)
        val muscles = worked.flatMap { it.primary }.toSet()
        for (st in cooldown) assertTrue(st.primary.any { it in muscles }, "${st.id} doesn't stretch $muscles")
        assertFalse(cooldown.any { it.id == "CALF_STRETCH" })
        // Legs day: a leg stretch.
        val legs = SessionBuilder.cooldown(library, AppState(), listOf("SQUAT", "CALF_RAISE").map(::ex), day)
        assertTrue(legs.any { Muscle.QUADS in it.primary || Muscle.CALVES in it.primary || Muscle.GLUTES in it.primary }, legs.map { it.id }.toString())
    }
}
