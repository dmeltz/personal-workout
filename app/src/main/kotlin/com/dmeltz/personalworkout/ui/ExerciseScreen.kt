package com.dmeltz.personalworkout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dmeltz.personalworkout.core.AppState
import com.dmeltz.personalworkout.core.Effort
import com.dmeltz.personalworkout.core.Exercise
import com.dmeltz.personalworkout.core.Figures
import com.dmeltz.personalworkout.core.Levels
import com.dmeltz.personalworkout.core.Library
import com.dmeltz.personalworkout.today
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import com.dmeltz.personalworkout.core.Measure
import com.dmeltz.personalworkout.core.Progression
import com.dmeltz.personalworkout.core.WorkoutRecord
import com.dmeltz.personalworkout.core.views
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One exercise: how to do it, setting your level, its ladder of variations, and history. */
@Composable
fun ExerciseScreen(
    exercise: Exercise,
    state: AppState,
    library: Library,
    records: List<WorkoutRecord>,
    /** Opened from a plan table cell: the variation that cell showed, shown first here. */
    planned: Int? = null,
    onState: (AppState) -> Unit,
    onBack: () -> Unit,
) {
    val s = state.exerciseState(exercise.id)
    // Where it starts when not started yet: the level set by hand, or the library's start.
    val start = Levels.current(state, exercise, today())
    val current = s?.variation ?: start.variation
    val shownVariation = planned?.coerceIn(exercise.variations.indices) ?: current
    val color = groupColors.getValue(exercise.group)
    Page(title = exercise.title, onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(exercise.group.label, style = MaterialTheme.typography.labelLarge)
            // The figure for the variation you are on (or will start with).
            FigureViews(exercise.figureAt(shownVariation), 170.dp)
            if (shownVariation != current) {
                Text(
                    "Shown: the variation planned for that day. You are on ${exercise.variation(current).name} now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            // How to do it, right under the figure.
            val v = exercise.variation(shownVariation)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(v.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(v.how, style = MaterialTheme.typography.bodyMedium)
                    Text("Form", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    exercise.cuesAt(shownVariation).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                    exercise.equipment?.let { Text("Needs: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline) }
                    VideoLink(v.videoUrl)
                }
            }
            ExerciseMuscles(exercise)
            // The level line opens the window to set it by hand, so it can't change by a stray tap.
            var settingLevel by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { settingLevel = true }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (s != null) {
                    Text(
                        "Level ${levelText(Progression.level(exercise, s))} · now ${exercise.dose(s.variation, s.sets, s.target)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(
                        "Not started yet. Starts at ${exercise.variation(start.variation).name}, " +
                            "${exercise.dose(start.variation, start.sets, start.target)}, when its turn comes.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Icon(Icons.Filled.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(" Set", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (settingLevel) MyLevelDialog(exercise, state, library, onState) { settingLevel = false }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(CardPadding)) { LadderDetail(exercise, s, start) }
            }

            Text("Variations, easiest first", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    exercise.variations.forEachIndexed { i, v ->
                        val here = current == i
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Each variation's own figure, in its main view.
                            Figures.views(exercise.figureAt(i)).firstOrNull()?.let { f ->
                                StickFigure(f, Modifier.width(84.dp).height(84.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${i + 1}. ${v.name}  (${v.min}–${exercise.amount(i, v.max)})" +
                                        if (here) (if (s != null) "  ← you are here" else "  ← you start here") else "",
                                    fontWeight = if (here) FontWeight.Bold else FontWeight.Normal,
                                    color = if (here) color else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(v.how, style = MaterialTheme.typography.bodySmall)
                                v.cues.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                                VideoLink(v.videoUrl, "Video")
                            }
                        }
                    }
                }
            }

            Text("Level over time", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val byDay = records.groupBy { it.day }.map { (d, rs) -> d to rs.last().levelAfter }.sortedBy { it.first }
            LevelChart(listOf(LineSeries(exercise.title, color, byDay)), Modifier.fillMaxWidth().height(180.dp))
            Text(
                "The level is the variation number plus how far you are through its range, so it climbs " +
                    "steadily even when you move to a harder variation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )

            Text(
                if (exercise.measure == Measure.REPS) "Reps per set over time" else "Seconds per set over time",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            val logged = records.filter { it.effort != Effort.SKIPPED && it.done.isNotEmpty() }.groupBy { it.day }
                .map { (d, rs) -> d to rs.last() }.sortedBy { it.first }
            val target = LineSeries("Target", Color.White, logged.map { (d, r) -> d to r.target.toDouble() })
            val done = LineSeries("Done (average)", color, logged.map { (d, r) -> d to r.done.average() })
            LevelChart(listOf(target, done), Modifier.fillMaxWidth().height(180.dp))
            Legend(listOf(target, done))
            val changes = records.zipWithNext().filter { (a, b) -> b.variationIndex != a.variationIndex }
            if (changes.isNotEmpty()) {
                val format = DateTimeFormatter.ofPattern("d MMM")
                Text(
                    "Drops in the target are moves to a new variation: " +
                        changes.joinToString("; ") { (_, b) -> "${LocalDate.ofEpochDay(b.day).format(format)} to ${b.variation}" } + ".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            if (records.isNotEmpty()) {
                Text("Recent logs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val format = DateTimeFormatter.ofPattern("EEE d MMM")
                for (r in records.takeLast(15).reversed()) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("${LocalDate.ofEpochDay(r.day).format(format)} · ${r.variation}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (r.effort == Effort.SKIPPED) "Skipped (target ${r.target})"
                                else "${r.done.joinToString(" / ")} ${exercise.unit}${if (r.perSide) " per side" else ""} (target ${r.target})",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(effortLabel(r.effort), color = effortColor(r.effort))
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
