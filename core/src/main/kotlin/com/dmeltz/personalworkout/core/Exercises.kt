package com.dmeltz.personalworkout.core

/** Muscle groups the week is balanced across. */
enum class Group(val label: String, val short: String) {
    PUSH("Push: chest, shoulders, triceps", "Push"),
    PULL("Pull: back, biceps, grip", "Pull"),
    LEGS("Legs and glutes", "Legs"),
    CORE("Core", "Core"),
    CONDITIONING("Conditioning", "Cardio"),
    /** Cooldown stretches. They have their own level, but don't count as muscle work or in the overall level. */
    FLEXIBILITY("Flexibility: cooldown stretches", "Flex"),
    ;

    /** Strength groups count toward the muscles' work and level, and the overall level. */
    val strength: Boolean get() = this != FLEXIBILITY
}

enum class Measure { REPS, SECONDS }

/** Muscles shown on the body map. */
enum class Muscle(val label: String) {
    CHEST("Chest"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    WRISTS("Wrists"),
    HANDS("Hands and grip"),
    ABS("Abs"),
    OBLIQUES("Obliques"),
    UPPER_BACK("Upper back"),
    LATS("Lats"),
    LOWER_BACK("Lower back"),
    GLUTES("Glutes"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    CALVES("Calves"),
    FEET("Feet and ankles"),
}

/**
 * How a one-sided movement is counted. The target is always per side: 8 means 8 on the left and 8 on
 * the right. [EACH]: all reps on one side, then the other. [ALTERNATE]: switch sides every rep.
 */
enum class Sides { NONE, EACH, ALTERNATE }

/**
 * One step on an exercise's ladder, from easiest to hardest. [min]..[max] is the target range per set
 * (per side for one-sided moves). [sides] overrides the exercise's when this variation differs.
 */
data class Variation(
    val name: String,
    val min: Int,
    val max: Int,
    val how: String,
    val cues: List<String>,
    val sides: Sides? = null,
    /** This variation's own stick figure in [Figures], when it differs from the exercise's. */
    val figure: String? = null,
    /** This variation's cues replace the exercise's (a different movement, such as Superman under bird dog). */
    val ownCues: Boolean = false,
    /** For a slow variation, the timing of one rep, which the workout counts out loud (see [Tempo]). */
    val tempo: List<TempoPhase> = emptyList(),
    /** The YouTube id of a video that shows this variation (Daniel, 2026-12-14: a demo for every exercise). */
    val video: String? = null,
) {
    /** The link the exercise page and the workout open, or null when there is no video. */
    val videoUrl: String? get() = video?.let { "https://www.youtube.com/watch?v=$it" }
}

/** One part of a slow rep: [word] is said as it starts ("Down"), and it lasts [seconds]. */
data class TempoPhase(val word: String, val seconds: Int)

/**
 * Counting a slow set (Daniel, 2026-11-26: a counter for the slow exercises, and count the reps too).
 * Rep after rep, each of the variation's phases is said as it starts and timed in seconds.
 */
object Tempo {
    /** Where a set is after [elapsed] seconds of counting. [rep] counts from 1; [second] from 1 within the phase. */
    data class Position(val rep: Int, val phase: Int, val second: Int) {
        /** The first second of a phase, when its word is said. */
        val phaseStart: Boolean get() = second == 1
    }

    fun repSeconds(phases: List<TempoPhase>): Int = phases.sumOf { it.seconds }

    fun at(phases: List<TempoPhase>, elapsed: Int): Position {
        val rep = repSeconds(phases)
        require(rep > 0) { "no tempo" }
        var t = elapsed % rep
        phases.forEachIndexed { i, p ->
            if (t < p.seconds) return Position(elapsed / rep + 1, i, t + 1)
            t -= p.seconds
        }
        error("unreachable")
    }

    /** Reps finished after [elapsed] seconds. */
    fun repsDone(phases: List<TempoPhase>, elapsed: Int): Int = elapsed / repSeconds(phases)

    fun parse(text: String): List<TempoPhase> = text.split(",").map { part ->
        val words = part.trim().split(" ").filter { it.isNotEmpty() }
        val seconds = words.lastOrNull()?.toIntOrNull()
        require(words.size >= 2 && seconds != null && seconds > 0) { "tempo part needs 'word seconds': $part" }
        TempoPhase(words.dropLast(1).joinToString(" "), seconds)
    }
}

/**
 * An exercise family, such as push-ups, with variations from easy to hard. Progress moves the target
 * up through each variation's range, then on to the next variation.
 */
data class Exercise(
    val id: String,
    val title: String,
    val group: Group,
    val measure: Measure,
    /** Whether, and how, sets are done on each side (split squats, side planks, dead bugs). */
    val sides: Sides,
    val sets: Int,
    /** Rest between sets, in seconds. */
    val rest: Int,
    /** The variation someone in reasonable shape starts on (0-based). */
    val start: Int,
    /** Lower comes into the plan sooner. Exercises with the same number start together. */
    val intro: Int,
    val equipment: String?,
    /** Name of the stick figure in [Figures]. */
    val figure: String,
    val cues: List<String>,
    val variations: List<Variation>,
    /** Muscles the exercise mainly works. */
    val primary: List<Muscle> = emptyList(),
    /** Muscles that help or stabilize. */
    val secondary: List<Muscle> = emptyList(),
    /** A stretch for the lower back and pelvis: preferred when two cooldown stretches fit today's muscles equally. */
    val lowerBack: Boolean = false,
) {
    fun variation(index: Int): Variation = variations[index.coerceIn(0, variations.lastIndex)]
    val unit: String get() = if (measure == Measure.REPS) "reps" else "s"

    /** The form cues for a variation: the exercise's and its own, or only its own when it says so. */
    fun cuesAt(variation: Int): List<String> = variation(variation).let { if (it.ownCues) it.cues else cues + it.cues }

    fun sidesAt(variation: Int): Sides = variation(variation).sides ?: sides

    /** The stick figure for a variation: its own, or the exercise's. */
    fun figureAt(variation: Int): String = variation(variation).figure ?: figure
    fun perSide(variation: Int): Boolean = sidesAt(variation) != Sides.NONE

    /** "8 reps" or "8 reps per side". */
    fun amount(variation: Int, n: Int): String = "$n $unit" + if (perSide(variation)) " per side" else ""

    /**
     * The whole dose, written the same way on every screen: "2 × 8 reps", or "Hold 40 s per side"
     * for a single hold (the cooldown stretches), never "1 sets".
     */
    fun dose(variation: Int, sets: Int, n: Int): String = when {
        sets == 1 && measure == Measure.SECONDS -> "Hold ${amount(variation, n)}"
        sets == 1 -> amount(variation, n)
        else -> "$sets × ${amount(variation, n)}"
    }

    /** The dose as it is read aloud: "2 sets of 8 reps", or "Hold 40 s per side". */
    fun doseSpoken(variation: Int, sets: Int, n: Int): String =
        if (sets == 1) dose(variation, sets, n) else "$sets sets of ${amount(variation, n)}"

    /** "Always 2 sets." or "One hold." for the cooldown stretches. */
    val setsNote: String get() = when {
        sets == 1 && measure == Measure.SECONDS -> "One hold"
        sets == 1 -> "One set"
        else -> "Always $sets sets"
    }

    /** How to do the sides for a target, in plain words, or null for a two-sided move. */
    fun sidesHow(variation: Int, n: Int): String? = when (sidesAt(variation)) {
        Sides.NONE -> null
        Sides.EACH -> if (measure == Measure.REPS) {
            "Do all $n reps on one side, then $n on the other ($n per side, ${n * 2} in total)."
        } else {
            "Hold $n s on one side, then $n s on the other."
        }
        Sides.ALTERNATE -> "Switch sides every rep: left, right, left… Count each side: $n per side is ${n * 2} reps in total."
    }
}

/**
 * A warm-up move; [figure] names its stick figure in [Figures], if it has one. Yoga poses also have
 * a form [cue], and [switchSides] poses change side halfway through.
 */
data class WarmupMove(
    val name: String,
    val seconds: Int,
    val figure: String? = null,
    val cue: String? = null,
    val switchSides: Boolean = false,
    val yoga: Boolean = false,
)

data class Library(
    val exercises: List<Exercise>,
    val warmup: List<WarmupMove>,
    val safety: List<String>,
    /** A short beginner yoga flow, done in order and repeated (see [yogaFor]). */
    val yoga: List<WarmupMove> = emptyList(),
) {
    /** The yoga flow: [yoga] in order, [YOGA_ROUNDS] times (the same every day). */
    fun yogaFor(@Suppress("UNUSED_PARAMETER") day: Day): List<WarmupMove> = List(YOGA_ROUNDS) { yoga }.flatten()

    /** The whole warm-up for a day: the joint moves (when [JOINT_MOVES] is on), then the day's yoga. */
    fun warmupFor(day: Day): List<WarmupMove> = (if (JOINT_MOVES) warmup else emptyList()) + yogaFor(day)

    companion object {
        /** Rounds of the yoga flow in each warm-up (about 2 minutes). */
        const val YOGA_ROUNDS = 3

        /**
         * Whether the warm-up starts with the joint moves (@warmup in exercises.txt). Off since
         * 2026-12-20: Daniel wants only the yoga flow for now. The moves stay in exercises.txt;
         * set this back to true to bring them back.
         */
        const val JOINT_MOVES = false
    }

    private val byId = exercises.associateBy { it.id }
    fun exercise(id: String): Exercise? = byId[id]
    fun inGroup(group: Group): List<Exercise> = exercises.filter { it.group == group }
}

/**
 * A stick figure pose, projected from the 3D model in tools/gen_figures.py: x, y and depth for each
 * joint in [Pose.JOINTS] order. x and y are in a 100 x 104 box (y down); a smaller depth is nearer.
 */
class Pose(val points: FloatArray) {
    fun x(joint: Int) = points[joint * 3]
    fun y(joint: Int) = points[joint * 3 + 1]
    fun depth(joint: Int) = points[joint * 3 + 2]

    companion object {
        const val HEAD = 0; const val EYE_L = 1; const val EYE_R = 2; const val NECK = 3
        const val SHOULDER_L = 4; const val ELBOW_L = 5; const val HAND_L = 6
        const val SHOULDER_R = 7; const val ELBOW_R = 8; const val HAND_R = 9
        const val PELVIS = 10
        const val HIP_L = 11; const val KNEE_L = 12; const val FOOT_L = 13; const val TOE_L = 14
        const val HIP_R = 15; const val KNEE_R = 16; const val FOOT_R = 17; const val TOE_R = 18
        const val JOINTS = 19

        /** The body's lines, as joint pairs. */
        val SEGMENTS = intArrayOf(
            NECK, HEAD, NECK, PELVIS, SHOULDER_L, SHOULDER_R, HIP_L, HIP_R,
            SHOULDER_L, ELBOW_L, ELBOW_L, HAND_L, SHOULDER_R, ELBOW_R, ELBOW_R, HAND_R,
            HIP_L, KNEE_L, KNEE_L, FOOT_L, FOOT_L, TOE_L, HIP_R, KNEE_R, KNEE_R, FOOT_R, FOOT_R, TOE_R,
        )
    }
}

/** Equipment and floor marks, already projected into the figure's box. */
sealed interface Prop {
    /** A bar seen along its length, a box edge, a door edge, or a faint mat outline. */
    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val width: Float, val faint: Boolean) : Prop
    /** A bar seen end-on. */
    data class Dot(val x: Float, val y: Float, val r: Float) : Prop
    data class Bag(val x: Float, val y: Float, val w: Float, val h: Float) : Prop
    /** A towel from a joint (a hand) to a fixed point. */
    data class Tether(val joint: Int, val x: Float, val y: Float) : Prop
}

/**
 * One view of an exercise, as [frames] the figure moves through: back and forth, or round in a
 * [loop]. [scale] is how much the body was shrunk to fit (1 = life size in the box); [floor] draws
 * the floor line at y = 90.
 */
class Figure(
    val frames: List<Pose>,
    val props: List<Prop>,
    val floor: Boolean,
    val scale: Float,
    val label: String,
    val loop: Boolean,
    val durationMs: Int,
)

/**
 * Parses the exercise library:
 *
 * ```
 * @exercise PUSHUP
 * title: Push-up
 * group: push
 * measure: reps
 * sets: 2
 * rest: 60
 * start: 1
 * intro: 1
 * figure: PUSHUP
 * muscles: chest triceps shoulders | abs
 * cue: A cue for every variation.
 * variation: Incline push-up | 8-15 | Hands on a table or counter.
 * cue: A cue for this variation only.
 *
 * @warmup
 * move: Arm circles | 30 | WU_ARMS
 *
 * @yoga
 * pose: Downward dog | 30 | YG_DOG | Hips high, arms long. | each
 *
 * @safety
 * line: Stop if something hurts.
 * ```
 *
 * Optional lines: "sides: each" or "sides: alternate" (the target is then per side), "equipment: pull-up bar",
 * "focus: lower back" (a stretch for the lower back and pelvis; see [Exercise.lowerBack]).
 * A variation can end with "| each", "| alternate" or "| none" when it differs from its exercise, and
 * a "figure:" line after a variation gives that variation its own stick figure. "cues: own" after a
 * variation means its cues replace the exercise's, for a variation that is a different movement.
 * "tempo: Down 3, Hold 1, Up 1" after a variation of reps times each rep; the workout counts it out.
 * "video: <YouTube id>" after a variation links a video that demonstrates it (the 11 characters after "v="). Lines starting with "//" and blank lines are ignored.
 */
object LibraryParser {
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

    private fun muscles(id: String, text: String): List<Muscle> =
        text.split(" ", ",").map { it.trim() }.filter { it.isNotEmpty() }.map { name ->
            Muscle.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: error("Exercise $id: unknown muscle $name")
        }

    private fun sides(id: String, text: String?): Sides? = when (text?.lowercase()) {
        null -> null
        "each" -> Sides.EACH
        "alternate" -> Sides.ALTERNATE
        "none" -> Sides.NONE
        else -> error("Exercise $id: sides must be each, alternate or none")
    }

    fun parse(text: String): Library {
        val exercises = mutableListOf<Exercise>()
        val warmup = mutableListOf<WarmupMove>()
        val yoga = mutableListOf<WarmupMove>()
        val safety = mutableListOf<String>()

        var section = ""
        var id: String? = null
        val fields = mutableMapOf<String, String>()
        val cues = mutableListOf<String>()
        val variations = mutableListOf<Variation>()
        var varName = ""; var varMin = 0; var varMax = 0; var varHow = ""; var varSides: Sides? = null; var varFigure: String? = null; var varOwnCues = false; var varTempo = emptyList<TempoPhase>(); var varVideo: String? = null
        val varCues = mutableListOf<String>()
        var inVariation = false

        fun flushVariation() {
            if (!inVariation) return
            variations += Variation(varName, varMin, varMax, varHow, varCues.toList(), varSides, varFigure, varOwnCues, varTempo, varVideo)
            varCues.clear(); varFigure = null; varOwnCues = false; varTempo = emptyList(); varVideo = null; inVariation = false
        }

        fun flushExercise() {
            val exId = id ?: return
            flushVariation()
            fun need(key: String) = fields[key] ?: error("Exercise $exId has no $key")
            val ex = Exercise(
                id = exId,
                title = need("title"),
                group = Group.entries.firstOrNull { it.name.equals(need("group"), ignoreCase = true) }
                    ?: error("Exercise $exId: unknown group ${fields["group"]}"),
                measure = when (need("measure")) {
                    "reps" -> Measure.REPS
                    "seconds" -> Measure.SECONDS
                    else -> error("Exercise $exId: measure must be reps or seconds")
                },
                sides = sides(exId, fields["sides"]) ?: Sides.NONE,
                sets = need("sets").toInt(),
                rest = need("rest").toInt(),
                start = (fields["start"] ?: "1").toInt() - 1,
                intro = (fields["intro"] ?: "9").toInt(),
                equipment = fields["equipment"],
                figure = need("figure"),
                cues = cues.toList(),
                variations = variations.toList(),
                primary = muscles(exId, need("muscles").substringBefore("|")),
                secondary = muscles(exId, need("muscles").substringAfter("|", "")),
                lowerBack = when (fields["focus"]) {
                    null -> false
                    "lower back" -> true
                    else -> error("Exercise $exId: focus must be 'lower back'")
                },
            )
            require(ex.variations.isNotEmpty()) { "Exercise $exId has no variations" }
            require(ex.start in ex.variations.indices) { "Exercise $exId: start is past the last variation" }
            exercises += ex
            id = null; fields.clear(); cues.clear(); variations.clear()
        }

        text.lineSequence().forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("//")) return@forEachIndexed
            fun fail(msg: String): Nothing = error("Exercises line ${index + 1}: $msg: $line")
            when {
                line.startsWith("@exercise ") -> { flushExercise(); section = "exercise"; id = line.substringAfter(" ").trim() }
                line == "@warmup" -> { flushExercise(); section = "warmup" }
                line == "@yoga" -> { flushExercise(); section = "yoga" }
                line == "@safety" -> { flushExercise(); section = "safety" }
                section == "warmup" && line.startsWith("move:") -> {
                    val parts = line.substringAfter(":").split("|").map { it.trim() }
                    if (parts.size !in 2..3) fail("move needs 'name | seconds | figure'")
                    warmup += WarmupMove(parts[0], parts[1].toIntOrNull() ?: fail("bad seconds"), parts.getOrNull(2))
                }
                section == "yoga" && line.startsWith("pose:") -> {
                    val parts = line.substringAfter(":").split("|").map { it.trim() }
                    if (parts.size !in 4..5) fail("pose needs 'name | seconds | figure | cue' and optionally '| each'")
                    if (parts.size == 5 && parts[4] != "each") fail("the last field can only be 'each'")
                    yoga += WarmupMove(parts[0], parts[1].toIntOrNull() ?: fail("bad seconds"), parts[2], parts[3], parts.size == 5, yoga = true)
                }
                section == "safety" && line.startsWith("line:") -> safety += line.substringAfter(":").trim()
                section != "exercise" -> fail("unrecognized line")
                line.startsWith("variation:") -> {
                    flushVariation()
                    val parts = line.substringAfter(":").split("|").map { it.trim() }
                    if (parts.size !in 3..4) fail("variation needs 'name | min-max | how[ | sides]'")
                    val range = parts[1].split("-").map { it.trim().toIntOrNull() ?: fail("bad range") }
                    if (range.size != 2 || range[0] < 1 || range[1] <= range[0]) fail("bad range")
                    varName = parts[0]; varMin = range[0]; varMax = range[1]; varHow = parts[2]
                    varSides = parts.getOrNull(3)?.let { sides(id ?: "", it) ?: fail("sides must be each, alternate or none") }
                    inVariation = true
                }
                inVariation && line.startsWith("figure:") -> varFigure = line.substringAfter(":").trim()
                inVariation && line == "cues: own" -> varOwnCues = true
                inVariation && line.startsWith("tempo:") -> varTempo = runCatching { Tempo.parse(line.substringAfter(":")) }.getOrElse { fail(it.message ?: "bad tempo") }
                inVariation && line.startsWith("video:") -> {
                    val video = line.substringAfter(":").trim()
                    if (!VIDEO_ID.matches(video)) fail("video needs a YouTube id, the 11 characters after v=")
                    varVideo = video
                }
                line.startsWith("cue:") -> (if (inVariation) varCues else cues) += line.substringAfter(":").trim()
                line.contains(":") -> {
                    val key = line.substringBefore(":").trim()
                    if (key !in setOf("title", "group", "measure", "sides", "sets", "rest", "start", "intro", "equipment", "figure", "muscles", "focus")) {
                        fail("unknown field")
                    }
                    fields[key] = line.substringAfter(":").trim()
                }
                else -> fail("unrecognized line")
            }
        }
        flushExercise()
        val ids = exercises.map { it.id }
        ids.groupBy { it }.filter { it.value.size > 1 }.keys.firstOrNull()?.let { error("Duplicate exercise $it") }
        return Library(exercises, warmup, safety, yoga)
    }
}

/** The views of an exercise's figure, main view first (for example the side, then the front). */
fun Figures.views(name: String): List<Figure> = listOfNotNull(all[name], all[name + "_2"])
