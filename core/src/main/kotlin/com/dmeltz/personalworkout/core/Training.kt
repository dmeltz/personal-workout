package com.dmeltz.personalworkout.core

import kotlinx.serialization.Serializable

/** Days are counted as epoch days (days since 1970-01-01) in the phone's time zone. */
typealias Day = Long

/** Day of week of an epoch day, 1 = Monday ... 7 = Sunday (1970-01-01 was a Thursday). */
fun weekday(day: Day): Int = (Math.floorMod(day + 3, 7L) + 1).toInt()

enum class Effort { EASY, OK, HARD, SKIPPED }

/** Where one exercise stands: which variation, the per-set target, and how many sets. */
@Serializable
data class ExerciseState(
    val variation: Int,
    val target: Int,
    val sets: Int,
    val introducedOn: Day,
    /** The last day it was really done. A skip doesn't move it, so a skipped exercise's muscles still count as due. */
    val lastDone: Day = -1,
    val times: Int = 0,
    /** Logs in a row rated hard or skipped. */
    val struggles: Int = 0,
    /** OK logs in a row at the full target since the target last went up (see [Progression.OKS_TO_RAISE]). */
    val oks: Int = 0,
)

/** A level set by hand: where an exercise not started yet will start. */
@Serializable
data class StartLevel(val variation: Int, val target: Int, val sets: Int)

@Serializable
data class LevelPoint(val day: Day, val overall: Double, val groups: Map<String, Double> = emptyMap())

/** A weigh-in, in kilograms. */
@Serializable
data class WeightEntry(val day: Day, val kg: Double)

@Serializable
data class AppState(
    val exercises: Map<String, ExerciseState> = emptyMap(),
    /** Days with a finished session, ascending. */
    val sessionDays: List<Day> = emptyList(),
    /** Days marked as capoeira days, ascending, besides the weekly ones. */
    val capoeiraDays: List<Day> = emptyList(),
    /** Weekly capoeira days, 1 = Monday ... 7 = Sunday. None since 2026-11-13: Daniel trains every day. */
    val capoeiraWeekdays: List<Int> = emptyList(),
    /** Weekly capoeira days switched off (no capoeira that week), ascending. */
    val noCapoeiraDays: List<Day> = emptyList(),
    /** Last day each muscle group was trained, by [Group] name. */
    val groupLastTrained: Map<String, Day> = emptyMap(),
    /** Overall and per-group level at the end of each training day. */
    val levelHistory: List<LevelPoint> = emptyList(),
    val sessionsCompleted: Int = 0,
    /** Planned rest days, 1 = Monday ... 7 = Sunday. They don't break the streak. None by default: training every day. */
    val restWeekdays: List<Int> = emptyList(),
    /** Past rest days from when there were weekly ones, so they still don't break the streak. */
    val restDays: List<Day> = emptyList(),
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val reminderEnabled: Boolean = true,
    val safetyAccepted: Boolean = false,
    /** Weekly weigh-ins, ascending by day. */
    val weights: List<WeightEntry> = emptyList(),
    /** "Not now" on the weigh-in card hides it until the next day. */
    val weighInSnoozedOn: Day = -1,
    val activeSession: ActiveSession? = null,
    /** Starting points set by hand for exercises not started yet, by exercise id. */
    val startLevels: Map<String, StartLevel> = emptyMap(),
    /** Read each exercise's instructions aloud during a session. */
    val readAloud: Boolean = true,
    /** Data format version; see [Migrations]. A state saved before versions existed reads as 0. */
    val version: Int = 0,
) {
    fun exerciseState(id: String): ExerciseState? = exercises[id]

    /** Where [ex] starts: the level set by hand for it, if any, otherwise the library's start. */
    fun initialState(ex: Exercise, today: Day): ExerciseState {
        val base = Progression.initial(ex, today)
        val set = startLevels[ex.id] ?: return base
        return base.copy(variation = set.variation, target = set.target)
    }

    /** A weigh-in is due when the last one was a week or more ago, unless put off today. */
    fun weighInDue(today: Day): Boolean =
        weighInSnoozedOn != today && (weights.lastOrNull()?.day ?: Long.MIN_VALUE) <= today - WEIGH_IN_DAYS

    fun trainedOn(day: Day): Boolean = sessionDays.binarySearch(day) >= 0

    fun isCapoeira(day: Day): Boolean = capoeiraDays.binarySearch(day) >= 0 ||
        (weekday(day) in capoeiraWeekdays && noCapoeiraDays.binarySearch(day) < 0)

    fun isRestDay(day: Day): Boolean = weekday(day) in restWeekdays || restDays.binarySearch(day) >= 0

    /** A planned day is done with a session, or with capoeira. */
    fun dayDone(day: Day): Boolean = trainedOn(day) || isCapoeira(day)

    private val firstDay: Day? get() = listOfNotNull(sessionDays.firstOrNull(), capoeiraDays.firstOrNull()).minOrNull()

    /**
     * Planned days done in a row. Rest days are passed over: they neither count nor break it.
     * Today counts once it's done; until then the streak runs up to yesterday.
     */
    fun streak(today: Day): Int {
        val first = firstDay ?: return 0
        var day = if (dayDone(today)) today else today - 1
        var count = 0
        while (day >= first) {
            when {
                dayDone(day) -> count++
                isRestDay(day) -> Unit
                else -> return count
            }
            day--
        }
        return count
    }
}

/** One logged exercise, as written to the history. */
@Serializable
data class WorkoutRecord(
    val timestamp: Long,
    val day: Day,
    val session: Int,
    val exerciseId: String,
    val exercise: String,
    val group: Group,
    val variationIndex: Int,
    val variation: String,
    val measure: Measure,
    val perSide: Boolean = false,
    val target: Int,
    val setsPlanned: Int,
    /** Reps or seconds done in each set. Empty when skipped. */
    val done: List<Int>,
    val effort: Effort,
    val levelBefore: Double,
    val levelAfter: Double,
    val nextVariation: String,
    val nextTarget: Int,
    val nextSets: Int,
    val capoeiraDay: Boolean = false,
    /** The user flagged the instructions as unclear. */
    val unclear: Boolean = false,
)

const val WEIGH_IN_DAYS = 7

/** Updates a saved state to the current exercise library. */
object Migrations {
    const val CURRENT = 4

    /** [records]: the whole workout log, for migrations that redo something from it. */
    fun run(
        library: Library,
        state: AppState,
        today: Day = java.time.LocalDate.now().toEpochDay(),
        records: List<WorkoutRecord> = emptyList(),
    ): AppState {
        var s = state
        if (s.version < 1) {
            // Version 1: alternating moves (dead bug, bird dog, archer push-up, Cossack squat) count per
            // side instead of both sides together, so their targets halve.
            s = s.copy(exercises = s.exercises.mapValues { (id, es) ->
                val ex = library.exercise(id)
                if (ex != null && ex.sidesAt(es.variation) == Sides.ALTERNATE) es.copy(target = (es.target + 1) / 2) else es
            })
        }
        if (s.version < 2) {
            // Version 2: always the exercise's usual sets; an extra set earned at the top of a ladder goes.
            s = s.copy(
                exercises = s.exercises.mapValues { (id, es) -> library.exercise(id)?.let { es.copy(sets = it.sets) } ?: es },
                startLevels = s.startLevels.mapValues { (id, l) -> library.exercise(id)?.let { l.copy(sets = it.sets) } ?: l },
            )
        }
        if (s.version < 3) {
            // Version 3 (2026-11-13): no weekly capoeira or rest days; Daniel trains every day. Past
            // weekly capoeira and rest days are kept as dates, so the streak doesn't change.
            val first = listOfNotNull(s.sessionDays.firstOrNull(), s.capoeiraDays.firstOrNull()).minOrNull()
            val past = if (first == null) emptyList() else (first until today).toList()
            val capoeira = past.filter { weekday(it) in s.capoeiraWeekdays && s.noCapoeiraDays.binarySearch(it) < 0 }
            val rest = past.filter { weekday(it) in s.restWeekdays }
            s = s.copy(
                capoeiraDays = (s.capoeiraDays + capoeira).distinct().sorted(),
                capoeiraWeekdays = emptyList(),
                noCapoeiraDays = emptyList(),
                restDays = (s.restDays + rest).distinct().sorted(),
                restWeekdays = emptyList(),
            )
        }
        if (s.version < 4 && records.isNotEmpty()) {
            // Version 4 (2026-12-14): a skip no longer counts as doing an exercise. Each exercise's
            // last day comes from its last log that wasn't skipped, and a day counts as trained when
            // at least one exercise was really done that day (a part-done workout counts, an
            // all-skipped one doesn't).
            val real = records.filter { it.effort != Effort.SKIPPED }
            val lastReal = real.groupBy { it.exerciseId }.mapValues { (_, rs) -> rs.maxOf { it.day } }
            val logged = records.map { it.day }.toSet()
            val realDays = real.map { it.day }.toSet()
            s = s.copy(
                exercises = s.exercises.mapValues { (id, es) -> es.copy(lastDone = lastReal[id] ?: -1) },
                sessionDays = (s.sessionDays.filter { it !in logged } + realDays).distinct().sorted(),
            )
        }
        // Exercises taken out of the library (bag rounds, 2026-11-07) leave today's unfinished session.
        s.activeSession?.let { a ->
            val keep = a.exerciseIds.filterIndexed { i, id -> i < a.position || library.exercise(id) != null || a.logged(id) != null }
            if (keep.size != a.exerciseIds.size) s = s.copy(activeSession = a.copy(exerciseIds = keep))
        }
        return s.copy(version = CURRENT)
    }
}

object Body {
    /** Records a weigh-in, replacing any earlier one on the same day. */
    fun logWeight(state: AppState, day: Day, kg: Double): AppState =
        state.copy(weights = (state.weights.filter { it.day != day } + WeightEntry(day, kg)).sortedBy { it.day })

    fun snooze(state: AppState, day: Day): AppState = state.copy(weighInSnoozedOn = day)

    /** Change over the last [days] days: latest minus the last weigh-in at least that long ago. Null without both. */
    fun change(state: AppState, today: Day, days: Int): Double? {
        val latest = state.weights.lastOrNull() ?: return null
        val earlier = state.weights.lastOrNull { it.day <= today - days } ?: return null
        return latest.kg - earlier.kg
    }
}

/** Levels set by hand ("I can already do this"). */
object Levels {
    /** [level] clamped to what the exercise allows: a real variation, a target in its range, and its usual sets. */
    fun clamp(ex: Exercise, level: StartLevel): StartLevel {
        val variation = level.variation.coerceIn(ex.variations.indices)
        val v = ex.variation(variation)
        return StartLevel(variation, level.target.coerceIn(v.min, v.max), ex.sets)
    }

    /** Where [ex] stands now, or where it will start. */
    fun current(state: AppState, ex: Exercise, today: Day): StartLevel {
        val s = state.exerciseState(ex.id) ?: state.initialState(ex, today)
        return StartLevel(s.variation, s.target, s.sets)
    }

    /**
     * Sets the levels in [levels], by exercise id. A started exercise moves there now; one not started
     * yet will start there. Today's level point is recorded again so the charts start from here.
     */
    fun set(library: Library, state: AppState, levels: Map<String, StartLevel>, today: Day): AppState {
        var exercises = state.exercises
        var starts = state.startLevels
        for ((id, wanted) in levels) {
            val ex = library.exercise(id) ?: continue
            val level = clamp(ex, wanted)
            val s = exercises[id]
            if (s != null) {
                exercises = exercises + (id to s.copy(variation = level.variation, target = level.target, sets = ex.sets, struggles = 0))
            } else {
                starts = starts + (id to level)
            }
        }
        val updated = state.copy(exercises = exercises, startLevels = starts)
        val point = Progression.levelPoint(library, updated, today) ?: return updated
        return updated.copy(levelHistory = (updated.levelHistory.filter { it.day != today } + point).sortedBy { it.day })
    }
}

object Progression {

    /** OK logs in a row at the full target it takes to raise the target one step (Daniel, 2026-12-17). */
    const val OKS_TO_RAISE = 5

    fun small(ex: Exercise) = if (ex.measure == Measure.REPS) 1 else 5
    fun big(ex: Exercise) = if (ex.measure == Measure.REPS) 2 else 10

    fun initial(ex: Exercise, today: Day): ExerciseState =
        ExerciseState(variation = ex.start, target = ex.variation(ex.start).min, sets = ex.sets, introducedOn = today)

    /**
     * Capacity on one scale across variations: the variation number (1 = easiest) plus how far the
     * target is through that variation's range. 2.5 means halfway up the second variation.
     */
    /** On the hardest variation with the target at the top of its range: time to decide what's next. */
    fun atTop(ex: Exercise, s: ExerciseState): Boolean =
        s.variation == ex.variations.lastIndex && s.target >= ex.variation(s.variation).max

    fun level(ex: Exercise, s: ExerciseState): Double {
        val v = ex.variation(s.variation)
        val within = ((s.target - v.min).toDouble() / (v.max - v.min)).coerceIn(0.0, 1.0)
        // The number of sets never changes (always the exercise's usual sets), so it isn't part of the level.
        return s.variation + 1 + within
    }

    /**
     * The next state after a log. Easy moves the target up two steps, the 5th OK in a row one step
     * (an OK before that keeps it), hard keeps it,
     * and a missed target or a skip moves it down. Past the top of a variation's range the next
     * variation starts at its bottom; below the bottom the previous variation resumes near its top.
     */
    fun apply(ex: Exercise, s: ExerciseState, done: List<Int>, effort: Effort, today: Day): ExerciseState {
        val v = ex.variation(s.variation)
        val achieved = done.minOrNull() ?: 0
        val hit = done.isNotEmpty() && achieved >= s.target
        val struggles = if (effort == Effort.HARD || effort == Effort.SKIPPED) s.struggles + 1 else 0
        // Already struggling (the last log was hard or skipped) before this one.
        val struggledBefore = s.struggles >= 1
        // OKs at the full target count up; the 5th in a row raises the target and starts the count again.
        val oks = if (effort == Effort.OK && hit) s.oks + 1 else 0
        val okRaise = oks >= OKS_TO_RAISE

        var variation = s.variation
        var target = when (effort) {
            Effort.SKIPPED -> s.target - big(ex)
            Effort.HARD -> if (hit) s.target else achieved
            Effort.OK -> if (!hit) achieved else if (okRaise) maxOf(s.target + small(ex), achieved) else maxOf(s.target, achieved)
            Effort.EASY -> if (hit) maxOf(s.target + big(ex), achieved + small(ex)) else maxOf(s.target, achieved)
        }
        // Two hard sessions in a row: ease off a step even if the target was reached, but not below
        // the variation's range (it was done in full, so it's no reason to step back a variation).
        if (effort == Effort.HARD && hit && struggles >= 2) target = maxOf(target - small(ex), minOf(s.target, v.min))

        if (target > v.max) {
            // Past the top of the range: the next variation, or, on the hardest one, the target stays
            // at its top. What comes after the top of the ladder is decided then.
            if (variation < ex.variations.lastIndex) { variation++; target = ex.variation(variation).min }
            else target = v.max
        } else if (target < v.min) {
            // A real miss below the range steps back a variation. A skip does only when it follows a
            // hard or skipped log (one skip on 2026-11-25 had sent single-leg bridges back to two legs).
            val stepBack = if (effort == Effort.SKIPPED) struggledBefore else achieved < v.min
            if (variation > 0 && stepBack) {
                variation--
                val prev = ex.variation(variation)
                target = prev.max - (prev.max - prev.min) / 3
            }
            // The easiest variation: the target may go below its range for what was really done, but
            // a skip alone doesn't (two skipped bear holds had made it 1 s, Daniel's report 2026-12-01).
            else if (effort == Effort.SKIPPED) target = maxOf(target, minOf(s.target, v.min))
        }
        return s.copy(
            variation = variation,
            target = target.coerceAtLeast(1),
            sets = ex.sets,
            lastDone = if (effort == Effort.SKIPPED) s.lastDone else today,
            times = s.times + 1,
            struggles = struggles,
            oks = if (okRaise || target != s.target || variation != s.variation) 0 else oks,
        )
    }

    /** Average level of the started exercises in a group, or null before any start. */
    fun groupLevel(library: Library, state: AppState, group: Group): Double? {
        val levels = library.inGroup(group).mapNotNull { ex -> state.exerciseState(ex.id)?.let { level(ex, it) } }
        return if (levels.isEmpty()) null else levels.average()
    }

    /** Average level of the started exercises that work [muscle] as a primary mover, or null before any start. */
    fun muscleLevel(library: Library, state: AppState, muscle: Muscle): Double? {
        val levels = library.exercises.filter { it.group.strength && muscle in it.primary }
            .mapNotNull { ex -> state.exerciseState(ex.id)?.let { level(ex, it) } }
        return if (levels.isEmpty()) null else levels.average()
    }

    /**
     * The last day an exercise really done (not skipped) mainly worked [muscle], or null if never: the
     * same rule as the planner, the plan table and the 3-in-10 line.
     */
    fun muscleLastWorked(library: Library, state: AppState, muscle: Muscle): Day? =
        library.exercises.filter { it.group.strength && muscle in it.primary }
            .mapNotNull { state.exerciseState(it.id)?.lastDone?.takeIf { d -> d >= 0 } }
            .maxOrNull()

    /** The muscles a list of exercises works: primary for any of them wins over secondary. */
    fun musclesOf(exercises: List<Exercise>): Map<Muscle, Boolean> {
        val primary = exercises.flatMap { it.primary }.toSet()
        val secondary = exercises.flatMap { it.secondary }.toSet() - primary
        return primary.associateWith { true } + secondary.associateWith { false }
    }

    /** Average of the strength group levels, or null before any exercise starts. Stretches have their own line. */
    fun overallLevel(library: Library, state: AppState): Double? {
        val groups = Group.entries.filter { it.strength }.mapNotNull { groupLevel(library, state, it) }
        return if (groups.isEmpty()) null else groups.average()
    }

    /**
     * Records [day]'s level point again from [state], after a log of that day was corrected. Only the
     * newest point is redone (a later day's point was built on the old result and stays), and only
     * when [day] already has one. The workout summary and Past workouts both correct through here.
     */
    fun relevel(library: Library, state: AppState, day: Day): AppState {
        if (state.levelHistory.lastOrNull()?.day != day) return state
        val point = levelPoint(library, state, day) ?: return state
        return state.copy(levelHistory = state.levelHistory.dropLast(1) + point)
    }

    fun levelPoint(library: Library, state: AppState, day: Day): LevelPoint? {
        val overall = overallLevel(library, state) ?: return null
        val groups = Group.entries.mapNotNull { g -> groupLevel(library, state, g)?.let { g.name to it } }.toMap()
        return LevelPoint(day, overall, groups)
    }
}
