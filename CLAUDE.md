# hgCOMMLINK: notes for Claude

Android app (Kotlin, Compose) plus a pure-Kotlin `core` engine that reproduces Chummer 5a's Shadowrun 5e numbers. See [docs/PLAN.md](docs/PLAN.md) for status and [docs/RELEASING.md](docs/RELEASING.md) for the release process. Contributor norms (how to build, the pull request rules, where to find work) are in [CONTRIBUTING.md](CONTRIBUTING.md); keep the two from disagreeing.

## Change log (always)

[CHANGELOG.md](CHANGELOG.md) is shown to players in the app (menu, What's new) and becomes the GitHub release notes and the Discord post.

- When a change is **visible to a player** (a fix, a new feature, changed behavior, a rules correction), add one line for it under `## [Unreleased]` in the same piece of work, under `### Added`, `### Changed` or `### Fixed`. Do not wait to be asked.
- Write it for a player, not a developer: what they will notice, in plain words. No class names or file paths. Say who reported a bug only if the user wants that.
- Do not log developer-only changes (tests, build, refactors, docs, CI, the debug app id).
- Never invent a version heading. Versions are created only by `tools/release.py`.

## Releases (never without asking)

- Do **not** bump `app.versionName`, create a `v*` tag, or push a tag on your own. Each release is the user's decision.
- When the user asks for a release, run `python tools/release.py X.Y.Z --dry-run` first and show the entries going out, then run it without `--dry-run`, and only add `--push` if the user says to push: that pushes a `release/X.Y.Z` branch and opens the pull request, never a commit to master. The script checks the tree, the branch, that `[Unreleased]` has entries, runs the full core tests on every Chummer data set in `chummer-supported.txt` (the data players are told to use; needs `../chummer5a` at the pin and takes several minutes), and runs the change log test. After the user merges the pull request, `python tools/release.py X.Y.Z --tag` tags master and pushes the tag; run it only when the user asks.
- Never put the signing key, its passwords, or the Discord webhook URL in the repo, in output, or in commit messages. The key lives in `C:\Users\kross\hgcommlink-signing\` and in GitHub secrets.

## Builds and the phone

- Debug and release are separate apps: debug is `studio.missmercury.hgcommlink.debug` ("hgCOMMLINK (debug)"), release is `studio.missmercury.hgcommlink`. `installDebug` never touches the release app. Use the `.debug` id with `adb shell am`, `run-as` and `logcat`.
- Never uninstall an app on the user's phone: that deletes characters kept in app storage.
- The phone is reached over wireless debugging (the IP and port change; ask for them if `adb devices` is empty). It must be unlocked to drive the UI.
- `:core:test` needs `chummer.src` (the Chummer checkout) and, for the full run, `chummer.reference` (the reference characters), both set in `~/.gradle/gradle.properties`, not in the repo; without `chummer.reference` the tests that need it are left out. CI runs only the change log test.
