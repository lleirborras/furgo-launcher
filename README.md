# Furgo Launcher

An Android home-screen launcher for car head units.
It targets aftermarket Android units of the StradaOS, CarWebGuru and AGAMA class.

Goals:

- Fast and sharp, even on weak hardware.
- Modern and clean, readable at a glance.
- Safe for the driver: nothing needs close attention while the vehicle moves.
- Extensible through widgets and plugins.
- Read-only vehicle data later. No CAN transmit and no OBD service 04.
- No telemetry.

## Status

Early development. There is nothing to install yet.

Core logic for these areas is built and tested: formatting and unit conversion, the app catalog, driving state and the passenger override, crash-loop safe mode, the capability report, the local log, settings, the setup step machine, default-home detection, the start classifier, feature permission status, cache trimming, dependency revalidation, multi-state widget slots, and location rounding with best-effort redaction of diagnostics.

There is no screen yet.
The app has a manifest and a test suite, but no activity, so you cannot try it on a radio.

The first installable build needs the home UI.
That work waits on the owner's approval of the screen design and on a hosting spike on a real head unit (issue #296).
No release date is set.

Current detail lives in [PLAN.md](PLAN.md).

## Targets

- `minSdk` 26, `targetSdk` 35, `compileSdk` 36.
- Reference unit class: Android 10 aftermarket radio.
- Wide landscape screens, from 1024x600 up to 2400x900.

## Building and testing

The build uses Gradle (wrapper included), JDK 21 and the Android SDK.
Exact commands, pinned versions and test notes are in [docs/dev-setup.md](docs/dev-setup.md).

The build also runs guards:

- a dependency denylist,
- a release APK size budget,
- a check that no test harness reaches a release build.

## Repository layout

- `app/`: the Android application module and its unit tests.
- `build-logic/`: Gradle scripts and rule files for the build guards.
- `docs/specs/`: requirements, ADRs, architecture, design and test plans. Start at [docs/specs/README.md](docs/specs/README.md).
- `docs/backlog/`: one file per task.
- `docs/workflow/`: how work is run on GitHub, CI/CD, preflight checklist, issue schema.
- `docs/research/`: research notes with sources.
- `scripts/`: repository checks, GitHub bootstrap and the overnight driver.
- `PLAN.md`: project memory, status and decisions.
- `.claude/agents/`: the agent team (analyst, architect, builder, reviewer and others).

## How work is done

GitHub issues are tasks.
Pull requests are changes.
CI and a review gate decide whether a change merges.

See [docs/workflow/implementation-workflow.md](docs/workflow/implementation-workflow.md) and [docs/workflow/ci-cd.md](docs/workflow/ci-cd.md).

## Privacy and safety

- No telemetry. The app does not send usage data anywhere, and it uses no network unless you turn on a feature that needs it.
- Driver-safety rules gate setup while the vehicle is moving. This is core policy only: there is no UI yet to enforce it, and a passenger override exists.
- Redaction of diagnostics is heuristic and best-effort, and location is rounded.

## License

Apache-2.0. See [LICENSE](LICENSE).
