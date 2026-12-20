package com.dmeltz.personalworkout.core

import kotlin.random.Random

/** Pip, the coach. Calm in the morning, angrier as the day goes by without training. */
enum class Mood { HAPPY, CALM, WAITING, ANNOYED, ANGRY }

object Mascot {
    const val NAME = "Pip"

    /** Pip's mood at [hour] (0–23) on [today], given the state and the reminder time. */
    fun mood(state: AppState, today: Day, hour: Int): Mood {
        if (state.dayDone(today)) return Mood.HAPPY
        val angryFrom = state.reminderHour.coerceIn(15, 23)
        return when {
            hour >= angryFrom -> Mood.ANGRY
            hour >= angryFrom - 3 -> Mood.ANNOYED
            hour >= 12 -> Mood.WAITING
            else -> Mood.CALM
        }
    }

    /** One line, picked the same way for the whole day so it doesn't change on every redraw. */
    private fun pick(lines: List<String>, seed: Long): String = lines[Random(seed).nextInt(lines.size)]

    fun greeting(mood: Mood, state: AppState, today: Day): String {
        val streak = state.streak(today)
        return pick(
            when (mood) {
                Mood.HAPPY -> listOf(
                    "Done for today. Nice work!",
                    "That's today's training done. Rest up!",
                    "Good job today. Steady wins.",
                )
                Mood.CALM -> listOf(
                    "Good morning! Ready for a short workout?",
                    "Morning! A short workout now and the day is yours.",
                    "Hi! Ready for today's workout?",
                )
                Mood.WAITING -> listOf(
                    "Still waiting for today's workout...",
                    "It's afternoon already. Time for today's workout?",
                    "Your exercises are ready when you are.",
                )
                Mood.ANNOYED -> listOf(
                    "Hey. The day is almost over. Workout time!",
                    "I'm getting impatient. It's a short one!",
                    if (streak > 0) "Don't lose your ${days(streak)} streak!" else "Come on, let's start a streak today.",
                )
                Mood.ANGRY -> listOf(
                    if (streak > 0) "Your ${days(streak)} streak is in danger! Now, please!" else "It's late and we haven't trained. Now!",
                    "I am NOT happy. Today's workout. Go!",
                    "Grrr. Workout. Right now.",
                )
            },
            today * 7 + mood.ordinal,
        )
    }

    /** "1 day" or "5 days". */
    fun days(n: Int): String = if (n == 1) "1 day" else "$n days"

    fun newExercise(): String = "New exercise! Read the cues first, and start easy."

    /** On the hardest variation with the target at its top. */
    fun topOfLadder(ex: Exercise): String =
        "You've reached the top of ${ex.title}. Tell Claude in the project and you'll decide together what comes next."

    /**
     * What a log does to next time, in words, worked out from the target before and after it, so it
     * always matches the numbers ("a step up" is never said when the target went down).
     */
    fun logged(ex: Exercise, before: ExerciseState, after: ExerciseState, effort: Effort, seed: Long): String {
        val next = ex.dose(after.variation, after.sets, after.target)
        return when {
            after.variation > before.variation -> "Level up! Next time: ${ex.variation(after.variation).name}, $next."
            after.variation < before.variation -> "That was a lot. Next time steps back to ${ex.variation(after.variation).name}, $next."
            Progression.atTop(ex, after) -> topOfLadder(ex)
            after.target > before.target -> pick(
                when (effort) {
                    Effort.EASY -> listOf("Strong! Next time up to $next.", "Easy? Then next time is a bit harder: $next.")
                    else -> listOf("Good, that's the right effort. A small step up next time: $next.", "Nice. Next time: $next.")
                },
                seed,
            )
            after.target < before.target -> when (effort) {
                Effort.SKIPPED -> pick(listOf("No problem. I'll make it easier next time: $next.", "Skipped. I'll ease off this one: $next."), seed)
                Effort.HARD -> "Hard is fine. I'll ease off a little next time: $next."
                else -> "Next time matches what you did: $next."
            }
            else -> when (effort) {
                Effort.HARD -> pick(listOf("Hard is fine. We'll hold here until it feels OK: $next.", "Well fought. Same target next time: $next."), seed)
                Effort.OK -> "${okCount(after)} Same target next time: $next."
                else -> "Same target next time: $next."
            }
        }
    }

    /**
     * Why today's target is what it is, from the last log of the exercise and where it stands now.
     * A level set by hand since that log is said so, instead of a reason the log doesn't give.
     */
    fun whyToday(ex: Exercise, last: WorkoutRecord, now: ExerciseState): String {
        val dose = ex.dose(now.variation, now.sets, now.target)
        val name = ex.variation(now.variation).name
        val nextIndex = ex.variations.indexOfFirst { it.name == last.nextVariation }
        if (nextIndex != now.variation || last.nextTarget != now.target) return "You set this level by hand since last time: $dose."
        return when {
            now.variation > last.variationIndex -> "You topped the range last time, so today moves up to $name: $dose."
            now.variation < last.variationIndex -> "Last time was too much, so today steps back to $name: $dose."
            Progression.atTop(ex, now) -> "You're at the top of this ladder: $dose. Time to decide with Claude what comes next."
            now.target > last.target && last.effort == Effort.OK && last.done.minOrNull() == last.target -> "${Progression.OKS_TO_RAISE} OKs in a row, so today's target goes up: $dose."
            now.target > last.target -> "It felt ${effortWord(last.effort)} last time, so today's target goes up: $dose."
            now.target < last.target -> when (last.effort) {
                Effort.SKIPPED -> "You skipped it last time, so today is easier: $dose."
                Effort.HARD -> "It felt hard last time, so today eases off a little: $dose."
                else -> "Last time you did less than the target, so today matches what you did: $dose."
            }
            last.effort == Effort.HARD -> "It felt hard last time, so the target holds: $dose."
            last.effort == Effort.OK && now.oks > 0 -> "${okCount(now)} Same target today: $dose."
            else -> "Same target as last time: $dose."
        }
    }

    /** "OK 2 of 5 in a row; the 5th moves the target up." */
    fun okCount(s: ExerciseState): String =
        "OK ${s.oks} of ${Progression.OKS_TO_RAISE} in a row; the ${Progression.OKS_TO_RAISE}th moves the target up."

    private fun effortWord(e: Effort) = when (e) {
        Effort.EASY -> "easy"
        Effort.OK -> "OK"
        Effort.HARD -> "hard"
        Effort.SKIPPED -> "skipped"
    }

    fun sessionDone(session: ActiveSession, library: Library, state: AppState? = null): String {
        val up = session.levelledUp.mapNotNull { library.exercise(it)?.title }
        // Exercises this workout brought to the top of their ladder.
        val top = if (state == null) emptyList() else session.undo.mapNotNull { u ->
            val ex = library.exercise(u.exerciseId) ?: return@mapNotNull null
            val now = state.exerciseState(ex.id) ?: return@mapNotNull null
            ex.title.takeIf { Progression.atTop(ex, now) && !Progression.atTop(ex, u.before) }
        }
        val base = when {
            up.isNotEmpty() -> "Level up on ${up.joinToString(" and ")}! Next time you'll try the harder version."
            session.skipped > 0 && session.skipped * 2 >= session.plannedCount -> "Tough day. Showing up counts, and I've eased things off."
            session.hard > session.easy -> "Solid work. Hard sessions build the most."
            else -> "Nice session. Steady progress is the goal."
        }
        return if (top.isEmpty()) base
        else "$base You've reached the top of ${top.joinToString(" and ")}: tell Claude in the project and you'll decide together what comes next."
    }

    /** A comment on overall progress for the progress screen. */
    fun progressComment(state: AppState, library: Library, today: Day): String {
        val level = Progression.overallLevel(library, state)
            ?: return "Do your first workout and I'll start tracking how you're doing."
        val monthAgo = state.levelHistory.lastOrNull { it.day <= today - 28 }
        val trend = when {
            monthAgo == null -> " I'll show the trend after a few weeks."
            level - monthAgo.overall >= 0.1 -> " Up %.1f from a month ago.".format(level - monthAgo.overall)
            else -> " About the same as a month ago. That's fine; plateaus come and go."
        }
        val weakest = Group.entries.filter { it != Group.CONDITIONING && it.strength }
            .mapNotNull { g -> Progression.groupLevel(library, state, g)?.let { g to it } }
            .minByOrNull { it.second }
        val focus = if (weakest != null) " Your weakest area is ${weakest.first.short.lowercase()}." else ""
        val weight = Body.change(state, today, 28)?.let { " Weight %+.1f kg over 4 weeks.".format(it) } ?: ""
        return "Overall level %.1f.".format(level) + trend + focus + weight
    }
}
