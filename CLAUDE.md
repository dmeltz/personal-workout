# Working on this app

- SPEC.md holds the app's rules and Daniel's decisions. Check every change against it, and update it in
  the same pull request whenever behaviour changes. If the code and SPEC.md disagree, ask Daniel which is right.
- Core logic is in `core/` and runs without Android: test it with `./gradlew :core:test`.
