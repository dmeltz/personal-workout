# Personal Workout

A personal Android app for short daily home workouts (about 20 minutes, warm-up included), aimed at steady muscle
build-up over months. Built from the English Practice app and keeps its structure, look, streak widget,
export, automatic upload to a private GitHub repository, and in-app Update button.

- 30 exercises in `app/src/main/assets/exercises.txt` (strength ladders and cooldown stretches), each
  a ladder of variations from easy to hard, with form cues and an animated stick figure.
- **How the app behaves (planning, progression, streak, screens) is in [SPEC.md](SPEC.md).** Keep it
  up to date with every change in behaviour.

## Installing

Every push to `main` builds the app on GitHub Actions and publishes it as a release.
On the phone, open the repository's **Releases** page, download `personal-workout.apk` from the
latest release and open it. After that, the in-app Update button installs new builds.

## Structure

- `core/`: plain Kotlin training logic (exercise library parser, progression, session builder, streak,
  levels), with tests. Runs without Android: `./gradlew :core:test`, or `gradle -p core test` without the Android SDK.
- `app/`: the Android app (Jetpack Compose), widget and reminder.
- `tools/gen_figures.py` generates the stick figures in `core/.../Figures.kt`.
