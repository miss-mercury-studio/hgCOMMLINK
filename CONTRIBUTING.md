# Contributing to hgCOMMLINK

Thanks for helping. This page is the front door: how to build and test, what a good pull request looks like, and where to find work. Release steps are in [docs/RELEASING.md](docs/RELEASING.md) and every test mode and workflow is in [docs/TESTING.md](docs/TESTING.md).

## First clone

1. Install JDK 17 and the Android SDK (compileSdk 36, minSdk 31).
2. Clone [chummer5a](https://github.com/chummer5a/chummer5a) next to this repo and check out the commit in `chummer-pin.txt`:
   ```
   git clone https://github.com/chummer5a/chummer5a.git ../chummer5a
   git -C ../chummer5a checkout "$(cat chummer-pin.txt)"
   ```
3. Tell Gradle where it is, once, in `~/.gradle/gradle.properties` (not in this repo):
   ```
   chummer.src=/path/to/chummer5a
   ```
   `chummer.reference` (a folder of private reference characters) is optional; you will not have it. Without it, the tests that need it are left out and the rest run.
4. Run the tests that need only public files: `./gradlew :core:test`.
5. Install the debug app on a phone: `./gradlew :app:installDebug`. It installs beside the release app as "hgCOMMLINK (debug)".

The full suite reads characters that cannot be public, so it does not run on a fresh clone. The owner runs it before each release, and the public set above is what CI runs on every pull request. A synthetic public fixture set that covers more is planned (issues #23 and #24).

## How we work

**Chummer is the oracle.** The app aims to produce the same numbers as desktop Chummer 5a. A rules change comes with a golden or fixture test that compares against Chummer's number. If the app disagrees with Chummer, that is a bug until shown otherwise.

**Every player-visible change gets one change log line**, in the same pull request, under `## [Unreleased]` in [CHANGELOG.md](CHANGELOG.md): `### Added`, `### Changed` or `### Fixed`. Write it for a player, in plain words, with no class names or file paths. Tests, build, refactors, docs and CI are not logged; put the `no-changelog` label on the pull request and say why. A check fails the pull request if app or core code changed and neither is done.

**Pull requests are small and do one thing.** One fix or one feature, with the tests for it. Unrelated cleanups go in their own pull request.

**Writing is part of the work.** Doc comments on anything non-obvious, docs updated when behavior changes, and issue text a stranger could act on.

**Releases are scripted and are the owner's decision.** Do not change `app.versionName` or create version headings or tags; `tools/release.py` does that.

## Where to find work

Open the [Issues](https://github.com/miss-mercury-studio/hgCOMMLINK/issues) tab. Start with the `good first issue` label, then `help wanted`. The area labels (`rules`, `creation`, `skills`, `accessibility`, `documentation`, `maintenance`) narrow the list, and the `epic` issues group related work. Comment on an issue before starting a large one.

## How a change is checked

- **Locally:** `./gradlew :core:test` (the public set).
- **In CI:** the Tests workflow runs the public core tests and builds the debug app; the Change log check runs on pull requests. Both must be green.
- **On a phone:** for anything the player sees, try it in the debug app and say what you tried in the pull request. Never uninstall an app on a test phone: that deletes characters kept in app storage. Debug and release are separate apps, so `installDebug` never touches the release app.

## Code style

Match the file you are in. A formatter and linter are planned (issue #15); this page will say so when they land.
