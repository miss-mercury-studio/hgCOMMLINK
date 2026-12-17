# Releasing hgCOMMLINK

How a version gets from this repo to testers' phones, and how feedback and bug reports come back.

## The short version

1. While you work, add a line for each player-visible change under `## [Unreleased]` in [CHANGELOG.md](../CHANGELOG.md). (Claude does this by itself; see [CLAUDE.md](../CLAUDE.md).)
2. When you want to release, open the release pull request:
   ```
   python tools/release.py 0.1.2 --dry-run     # check, and show the entries going out
   python tools/release.py 0.1.2 --push        # branch release/0.1.2, rename [Unreleased], bump the version, commit, push, open the PR
   ```
   master takes changes only through pull requests, so the script never commits to master. Before it edits anything it runs the **data set gate**: the full core tests on every Chummer data set in [chummer-supported.txt](../chummer-supported.txt) (the pinned data, now Chummer stable 5.226.0, and the stable release players are sent to). That takes a few minutes per set, needs `../chummer5a` checked out at the pin, and downloads each stable release once into `~/.cache/hgcommlink-chummer`. Players bring their own Chummer data, so a release is not cut unless the data we tell them to use passes. `--skip-data-tests` exists for emergencies only. The script refuses if the tree is dirty, you are not on master, master differs from origin, the tag or the branch exists, `[Unreleased]` is empty, or the version is not higher than the current one. Without `--push` it commits on the branch and prints the push and `gh pr create` commands.
3. Merge the pull request once its checks are green. It changes only `CHANGELOG.md` and `gradle.properties`, so the change log check passes on its own.
4. Tag the merged commit:
   ```
   python tools/release.py 0.1.2 --tag         # fetches, checks master carries the release commit, tags v0.1.2, pushes the tag
   ```
   It refuses if local master differs from origin, if master's `app.versionName` or the change log's newest entry is not 0.1.2, or if the tag exists. A release is therefore two decisions: opening the pull request, and tagging after the merge.
5. The push of the tag starts [release.yml](../.github/workflows/release.yml): it builds the signed APK and the Play app bundle, creates the GitHub Release with the change log section as its notes, and attaches `hgCOMMLINK-x.y.z.apk`. The bundle (`hgCOMMLINK-x.y.z.aab`, the same app) is kept as an artifact of the workflow run for 30 days, not attached to the release; download it from the run's page and upload it to Play by hand. The repo's Discord webhook (see "The Discord announcement" below) sees the new release and posts it to `#releases`; the workflow itself does not talk to Discord.

Doing it by hand is the same things: on a branch, rename `[Unreleased]` to `[x.y.z] - date` (and add a fresh empty one above it), set `app.versionName=x.y.z` in [gradle.properties](../gradle.properties), commit, open and merge the pull request, then tag master `vx.y.z` and push the tag.

The workflow refuses to run if the tag, `app.versionName` and the change log disagree, and a unit test fails if the newest change log entry does not match `app.versionName`. So a stale log cannot ship.

The release commit carries no trailer unless `HGCOMMLINK_COMMIT_TRAILER` is set in the environment (for example a `Co-Authored-By` line).

**On pull requests**, [changelog-check.yml](../.github/workflows/changelog-check.yml) fails if app or core code changed without a new `[Unreleased]` entry. Add the `no-changelog` label to a pull request that players will not notice (tests, refactors, CI). It does not run on direct pushes to master.

**Version numbers** are SemVer: `0.1.1` is a fix, `0.2.0` is new features, `1.0.0` is "feature complete enough to call it done". Android's internal `versionCode` is worked out from it (`major*10000 + minor*100 + patch`), so it always rises with the version and never needs editing.

**What's new** in the app reads `CHANGELOG.md` straight from the APK, so write each line for a player, not a developer.

## The signing key (read this once)

Android only installs an update over an existing app if both APKs were **signed with the same key**. The key lives in a keystore file. If it is lost or replaced, nobody can update: they would have to uninstall first, which deletes the characters stored inside the app. So:

- **The keystore is permanent.** One key for the life of the app.
- **It must never be committed or shared.** Anyone with the file and passwords can publish "updates" that install over yours. `.gitignore` already blocks `*.jks` and `*.keystore`.
- **It must be backed up.** There is no recovery if it is lost.

Where things are:

| What | Where |
|---|---|
| Keystore file | `C:\Users\kross\hgcommlink-signing\hgcommlink-release.jks` |
| Passwords and alias | `C:\Users\kross\hgcommlink-signing\keystore.properties` (same folder; not in the repo) |
| Used by CI | GitHub repo secrets (below) |
| Key details | RSA 4096, alias `hgcommlink`, valid 100 years |
| Fingerprint (SHA-256) | `88:66:C2:82:8B:3B:CE:B7:60:04:58:D4:14:FE:F4:3F:CB:9A:C6:CF:F0:60:5D:99:7D:5F:82:9A:6B:71:22:BE` |

**To back it up:** copy the whole `hgcommlink-signing` folder into a password manager's secure attachments (or an encrypted drive). Keep it somewhere that is not this PC. Do this now.

**Local release build** (on this PC, no GitHub needed): `./gradlew :app:assembleRelease` for the APK (lands in `app/build/outputs/apk/release/`) and `./gradlew :app:bundleRelease` for the Play bundle (`app/build/outputs/bundle/release/app-release.aab`). Gradle finds `keystore.properties` itself. Without the file the build is simply unsigned.

**Check a signature:** `apksigner verify --print-certs app-release.apk` (in the Android SDK's `build-tools`). The SHA-256 must match the fingerprint above.

**Debug and release are two separate apps.** The debug build has its own id (`studio.missmercury.hgcommlink.debug`) and shows as "hgCOMMLINK (debug)" in the launcher, with a `-debug` version. It is signed with Android Studio's debug key, the release with the permanent key, and Android treats them as different apps, so they install **side by side**: use `installDebug` all day, and install a release APK whenever you want to test one, with no uninstalling either way. Each has its own characters, backups and folder permission, so point the debug app at a test folder (or the same folder, if you are careful about editing the same character in both).

Commands that name the app need the right id: `adb shell am force-stop studio.missmercury.hgcommlink.debug`, `adb shell run-as studio.missmercury.hgcommlink.debug ...` (only the debug build allows `run-as`), `adb logcat -b crash -d`.

**Phones that still have the old debug build** (installed before this change, id `studio.missmercury.hgcommlink`, debug-signed) must uninstall it once before the release installs. See "Switching from the old debug build" below.

### Switching from the old debug build (one time)

Testers who installed a debug build before 0.1.1 see "App not installed" when they try the release APK. Android refuses an update signed with a different key. They uninstall the old app first, then install the release, then use the menu, "Choose a shared folder", and pick the same folder as before to bring their characters back. Characters kept in app storage (no shared folder chosen) are deleted by the uninstall, so share them out of the app first. The game data is inside the APK and needs no export.

### GitHub secrets the workflow needs

Repo, Settings, Secrets and variables, Actions, "New repository secret":

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_B64` | The keystore file, base64-encoded: `base64 -w0 hgcommlink-release.jks` |
| `RELEASE_STORE_PASSWORD` | `storePassword` from `keystore.properties` |
| `RELEASE_KEY_ALIAS` | `hgcommlink` |
| `RELEASE_KEY_PASSWORD` | `keyPassword` from `keystore.properties` |

## One app, two ways to ship it

The GitHub APK and the Google Play bundle are the same app: the same package id, signing key and bundled Chummer data. The only difference is where it is published. The app includes Chummer's latest stable game data (about 9 MB), unpacked on first run and after each update. A player who wants another Chummer version can import its release zip or folder from the menu (Game data). The import is kept in its own folder, so the bundled data is never overwritten and "use the version that came with the app" just removes the import (`GameDataStore`, `GameDataImporter`).

## Chummer's data

The app ships Chummer's game data, so CI checks out [chummer5a](https://github.com/chummer5a/chummer5a) at the commit in [chummer-pin.txt](../chummer-pin.txt). Releases use that commit, not whatever upstream is today, so a build is repeatable. To take newer game data: update the pin, run the tests locally against that checkout, and note it in the change log.

[chummer-supported.txt](../chummer-supported.txt) lists the Chummer data sets the engine is checked against (by fingerprint, with a source: the pin, or a chummer5a release tag), and the release workflow fails if the pinned data is not on it. `python tools/data_sets.py gate` runs the full tests on every line; `tools/release.py` does that before tagging. `python tools/sync_chummer.py status` shows what a newer Chummer commit changes in `data/` and `lang/` and warns when it is newer than the engine is checked against; `pin` moves `chummer-pin.txt`. Players can import another Chummer version, usually a stable release, so test those too:

```
python tools/data_sets.py test --zip Chummer5.226.0.zip     # runs :core:test on that release's data (needs ../chummer5a at the pin for the test characters)
python tools/data_sets.py fingerprint Chummer5.226.0.zip    # the line to add to chummer-supported.txt once the tests pass
```

What identifies a data set, and where its parts are:

- **Release zip layout:** flat, with `data/`, `lang/` and `customdata/` at the zip root (no `Chummer/` folder), plus `changelog.txt` and the program files. The app also accepts them under one folder level, so a repo-style `Chummer/data/...` works.
- **Version:** the data XML carries no version marker. `changelog.txt` at the zip root starts with `Future Build N`, then `Build M`; the version is the first `Build` after the "Future" heading. The source repo has no such file at its root.
- **Fingerprint:** the only reliable identity. It is a SHA-256 over the sorted list of `data/*.xml` names and each file's SHA-256, with carriage returns removed from the contents first, so Windows and Linux checkouts and the release zip agree. The Kotlin code (`GameDataVersion`) and `tools/data_sets.py` compute the same value.
- **Stable release vs the pin:** they differ (about 45 data files changed between the pinned nightly and 5.226.0, and 5.226.0 has no `drugs.xml`), which is why both are in `chummer-supported.txt`.
- **What to tell players to download:** the release zip (about 44 MB), not "Download ZIP" of the repository, which is about 600 MB.

Chummer changes its data format between builds (for example how `weaponcategorydice` is written), so a new release can need engine changes before it is listed. `DataSetDriftTest` helps: it fails when a data set has a kind of bonus node (`bonus-shapes.txt`) that no checked data set had, or a catalog that comes out empty. After making sure the engine reads the new shapes, add them with `./gradlew -Pchummer.updateShapes=true :core:test --tests chummer.core.engine.DataSetDriftTest` (run it once per data set; it merges).

[chummer-watch.yml](../.github/workflows/chummer-watch.yml) checks every Monday whether Chummer has a newer stable release than the supported list. If so it runs the drift test on that release and opens an issue with the result and the steps to support it. Nothing changes for players until you add the release to the list.

## What the app stores

All in the app's private storage, none of it sent anywhere by the app:

- `characters/` (characters and settings kept in app storage, when no shared folder is chosen), `backups/` (the earlier copy made before each save), and the `storage` preferences (the folder choice). These are in the phone's Google backup (Android Auto Backup, switched on in the manifest, rules in `res/xml/data_extraction_rules.xml`) and come back on a new phone. Keep the total well under Auto Backup's 25 MB. The permission to use a shared folder does not come back, so the app shows a one-time message asking the player to choose it again. Players can turn backup off in the phone's settings.
- Not backed up, rebuilt from the app: the game data (about 9 MB), the amended cache, `user-settings/`, `user-customdata/`, the crash report.

To test: on a phone that holds no real characters, run the **debug** app, `adb shell bmgr backupnow studio.missmercury.hgcommlink.debug`, reinstall the debug app, and check the characters are back. Never uninstall the release app.

## Getting the APK to testers

- Public repo: testers open the repo's **Releases** page on their phone and tap the `.apk` (Android asks to allow installs from the browser the first time).
- **Obtainium** (a free app) can watch the repo's releases and install updates automatically. Point it at the repo URL. Recommended for regular testers.
- Each release is also announced in Discord `#releases` by the repo webhook, with the notes and a link.

## The Discord announcement

Discord posts come from a **GitHub repo webhook**, not from the release workflow, and there is no Discord secret in Actions. Setup, once:

1. Discord: `#releases` channel settings, Integrations, Webhooks, New webhook, Copy Webhook URL.
2. GitHub: repo Settings, Webhooks, Add webhook:
   - Payload URL: the Discord URL with `/github` added on the end (`https://discord.com/api/webhooks/<id>/<token>/github`).
   - Content type: `application/json`.
   - Secret: leave empty (Discord does not use one).
   - Events: "Let me select individual events", tick only **Releases**.
3. Treat the Discord URL like a password: it lets anyone post to the channel. If it leaks, delete the webhook in Discord and add a new one.

A new webhook only sends a test "ping", which Discord accepts but does not show. A post appears when a **release** is published.

**Resending an announcement.** Redelivering an old delivery in GitHub replays the stored payload, with its old links (after the move to the org it still pointed at the old owner). To send a fresh one with current links, unpublish and publish the release again:
```
gh release edit vX.Y.Z --draft=true
gh release edit vX.Y.Z --draft=false
```
The tag, notes and APK are untouched. Check the webhook's Recent Deliveries tab: `published` should be 204.

## Discord and GitHub: where feedback goes

| Channel | Use |
|---|---|
| `#releases` | Read-only. Filled by the webhook. |
| `#feedback` | Ideas and "this is confusing". Anything. |
| `#bug-reports` | A forum channel. Pin the template below. |

Pinned template for `#bug-reports`:

```
App version (menu > What's new > Installed):
Phone and Android version:
What you did, from opening the app:
What you expected:
What happened:
Screenshot if you have one:
```

Triage: a bug that reproduces becomes a GitHub Issue (the repo has a bug and a feedback form under [.github/ISSUE_TEMPLATE](../.github/ISSUE_TEMPLATE)), labelled `from-discord`, with a link back to the thread. Fixed bugs go into the change log under `### Fixed` with a plain-language line, so testers see it in What's new and in `#releases`. Close the Discord thread when the release that fixes it ships.

## Related docs

- [FEEDBACK.md](FEEDBACK.md): how crash reports, app feedback, Discord, GitHub and Google Play reports all become GitHub issues.
- [PLAY_STORE.md](PLAY_STORE.md): a draft of the Google Play closed beta (listing text, forms, decisions to make first).

## Not built yet

- An in-app "update available" check.
- Automatic upload of the app bundle to Google Play.
- Capturing app freezes (only crashes are caught by the app; Play Console shows freezes once the app is on Play).
