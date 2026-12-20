# Personal Workout: spec

The rules the app follows and Daniel's decisions behind them. Every change that alters behaviour
updates this file in the same pull request, and reviews check the code against it. When the code and
this file disagree, one of them is a bug: ask Daniel which.

## Goal and person

- Short daily home workouts for steady muscle build-up over months, against age-related muscle loss.
  Not fast results.
- Daniel: 43, 174 cm, about 76 kg, no limitations. Equipment: pull-up bar and a small grass yard.
  Boxing bag work was removed (2026-11-07).

## Training days

- Train every day. There are no planned rest days and no capoeira days (2026-11-13). Past capoeira
  and rest dates still count for the streak.
- A day counts as trained, for the streak, the widget, the reminder and the plan table, once at least
  one exercise was really done that day (not skipped). A part-done workout counts; an all-skipped one
  doesn't (2026-12-14).
- The workout timer starts only when Daniel taps "Start the warm-up" or skips the warm-up.

## Workout shape, in order

1. Warm-up: the joint moves, then the yoga flow: sun reach and fold, downward dog, cobra, 15 s each,
   3 rounds, the same every day. Yoga is not muscle work.
2. Strength exercises, at least 3. Round robin across groups, conditioning last. Two exercises that
   mainly work the same muscle may both be in a workout, but never one right after the other when any
   order avoids it (2026-12-14).
3. Cooldown: 2 stretches for the muscles this workout worked (warm muscles only). A lower back and
   pelvis stretch only breaks ties. One hold each.

- Length: about 12 minutes of exercises plus about 4 minutes of warm-up. Longer is fine when the
  3-in-10 rule needs it, up to 25 minutes in all, warm-up and cooldown included (2026-12-14). Past
  that, the exercises whose muscles are least overdue wait for the next days.

## Planning rules

- Every muscle is mainly worked (a primary muscle of an exercise really done) at least 3 times in any
  10 days. A muscle falls due 3 days after it was last worked. Skipped exercises don't count as work.
- Prefer exercises whose muscles weren't worked yesterday, and that don't repeat a muscle already in
  the workout, when there is a choice.
- An exercise not done for 10 days comes back. Conditioning comes back every 3 days.
- New exercises join one at a time, at least 3 days apart, after the first 3 workouts. A muscle that
  no started exercise works gets one at once. An exercise with 2 hard or skipped logs in a row holds
  back new exercises in its own group only.
- Stretches don't count as muscle work, for the 3-in-10 rule, or in the overall level.
- The plan table (My progress) shows yesterday and today as they went, then the forecast, which
  assumes every exercise done at its target and rated OK.

## Progression

- Strength exercises are always 2 sets. Sets never change and are not part of the level. Stretches
  are one hold, 30 to 60 s, then a deeper variation.
- Each exercise is a ladder of variations, each with a target range (about 6 to 15 reps). Easy: +2
  reps or +10 s. OK: the target holds until the 5th OK in a row at the full target, which adds +1 or +5
  (Daniel, 2026-12-17; Easy, Hard, a skip or a miss starts the count again). Hard: the target holds; a second hard in a row eases off one step, but
  not below the variation's range. Fewer than the target: next time is what was done.
- Past the top of a range: the next variation, at the bottom of its range. At the top of the hardest
  variation the target stays there, and the app tells Daniel to decide what is next with Claude.
- A skip lowers the target, but not below the current variation's range. Only a real miss (below the
  range) or a skip right after a hard or skipped log steps back a variation (2026-12-14).
- One-sided moves: the target is per side.
- Level = variation number + how far the target is through its range. A muscle's level averages the
  started exercises that mainly work it; a group's averages its started exercises; overall averages
  the strength groups.
- "Last worked" anywhere in the app means the last day an exercise really done mainly worked it.

## During an exercise

- The instructions and every form cue are read aloud each time; the first set waits until the reading
  ends.
- Sets and rests run by themselves. Slow variations and calf raises have a spoken tempo counter: a
  counted set waits for Start ("Time for set 2. Tap Start when you're ready.") and each rep's number
  is said with its last phase ("Up, 3"), 2026-12-15. One-sided sets have a 5 s change-side step with
  "Change side" said.
- After the last set: Easy, OK or Hard. No answer in 10 seconds logs OK (2026-12-14).
- Pause panel: previous exercise (doing it again replaces its result), start over, skip exercise,
  Finish now, restart the whole workout.
- Finish now ends the workout: the exercises not done yet are left out, not skipped, so their targets
  don't change and their muscles stay due. A workout left part-done and not continued that day is
  finished as it stood the next time the app opens.
- Music from any app gets quieter while the app speaks; the workout screen has YouTube Music controls.
- "Watch on YouTube" under the instructions opens a video that demonstrates the current variation.

## Screens

- Home: Pip, streak, level, today's plan with one time estimate (the same as the workout's own
  plan), the weekly weigh-in card.
- Exercise page: the form description right under the figure. The level changes only through the
  Save/Cancel window opened from the Level line.
- Every variation has a YouTube demo video (Daniel, 2026-12-14): "Watch on YouTube" for the variation
  shown, and a "Video" link beside each variation in the ladder. The ids are `video:` lines in
  `exercises.txt`; Daniel checks new links before they go in.
- My progress: an interactive body map (tap a muscle to light its row, and back), the muscle-by-day
  table (cells show exercise figures and open the exercise), past workouts with edit and delete, the
  weight chart.
- A report button on every screen sends a note and a screenshot to the data repository.

## Data and updates

- After every workout the full history uploads to `progress/personal-workout.json` in the private
  data repository (needs the GitHub token in Settings). Reports go to `reports/` there.
- Export button, works offline, in-app Update from GitHub releases. Every merge to `main` makes a
  release.
