"""Cut a release in two steps, through a pull request:

  python tools/release.py 0.1.2 --dry-run   check, and show the entries going out; change nothing
  python tools/release.py 0.1.2             step 1: branch release/0.1.2 off master, rename [Unreleased], bump the version,
                                            run the data set gate and the change log test, commit; print how to push
  python tools/release.py 0.1.2 --push      step 1, then push the branch and open the pull request
  (merge the pull request on GitHub; CI runs the tests on it)
  python tools/release.py 0.1.2 --tag       step 2: check master carries the release commit, tag vX.Y.Z there, push the tag,
                                            which starts the release workflow

master takes changes only through pull requests, so the script never commits to master. The tag is pushed by a person,
after the merge, so a release is always a decision made twice: once to open the pull request, once to tag.

Step 1 refuses unless the tree is clean, you are on master and up to date with origin, the tag and the branch are new,
[Unreleased] has entries, and the version is higher than the current one. The data set gate (the full core tests on every
Chummer data set in chummer-supported.txt) runs before anything is edited; --skip-data-tests is for emergencies.

Step 2 refuses unless master (after a fetch) says app.versionName=X.Y.Z, the change log's newest entry is X.Y.Z, the local
master equals origin/master, and the tag does not exist anywhere.
"""
import argparse
import datetime
import os
import re
import subprocess
import sys


def run(root, *cmd, check=True):
    p = subprocess.run(cmd, cwd=root, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, universal_newlines=True)
    if check and p.returncode != 0:
        sys.exit("Command failed: %s\n%s" % (" ".join(cmd), p.stdout))
    return p.stdout.strip()


def parse_version(v):
    m = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", v)
    if not m:
        sys.exit("Version must look like 0.1.2 (major.minor.patch), got %r" % v)
    return tuple(int(x) for x in m.groups())


def unreleased_body(text):
    """The lines under ## [Unreleased], up to the next ## heading."""
    m = re.search(r"^## \[Unreleased\][^\n]*\n(.*?)(?=^## |\Z)", text, re.S | re.M)
    if not m:
        sys.exit("CHANGELOG.md has no '## [Unreleased]' section.")
    return m.group(1)


def newest_release(text):
    """The version of the first '## [x.y.z] - date' heading, or None."""
    m = re.search(r"^## \[(\d+\.\d+\.\d+)\] - ", text, re.M)
    return m.group(1) if m else None


def read(path):
    with open(path, encoding="utf-8", newline="") as f:
        return f.read()


def write(path, text):
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(text)


def version_in(props):
    m = re.search(r"^app\.versionName=(\S+)", props, re.M)
    if not m:
        sys.exit("gradle.properties has no app.versionName.")
    return m.group(1)


def trailer():
    """An optional trailer for the release commit (for example a Co-Authored-By line), from the environment."""
    t = os.environ.get("HGCOMMLINK_COMMIT_TRAILER", "").strip()
    return "\n\n" + t if t else ""


def prepare(a, root, tag, branch):
    """Step 1: the release branch with the release commit on it."""
    props_path = os.path.join(root, "gradle.properties")
    log_path = os.path.join(root, "CHANGELOG.md")
    props = read(props_path)
    current = version_in(props)
    if parse_version(a.version) <= parse_version(current):
        sys.exit("Version %s is not higher than the current %s." % (a.version, current))

    problems = []
    if run(root, "git", "status", "--porcelain"):
        problems.append("The working tree has uncommitted changes. Commit or stash them first.")
    if run(root, "git", "rev-parse", "--abbrev-ref", "HEAD") != "master":
        problems.append("Not on master; a release branches off master.")
    if run(root, "git", "tag", "--list", tag):
        problems.append("Tag %s already exists." % tag)
    if run(root, "git", "branch", "--list", branch):
        problems.append("Branch %s already exists. Delete it or pick another version." % branch)
    if not a.no_remote:
        run(root, "git", "fetch", "origin", "--tags", "--quiet")
        behind = run(root, "git", "rev-list", "--count", "HEAD..origin/master", check=False)
        if behind not in ("", "0"):
            problems.append("master is %s commit(s) behind origin/master. Pull first." % behind)
        ahead = run(root, "git", "rev-list", "--count", "origin/master..HEAD", check=False)
        if ahead not in ("", "0"):
            problems.append("master is %s commit(s) ahead of origin/master. master only takes pull requests; move them to a branch." % ahead)
        if run(root, "git", "ls-remote", "--tags", "origin", tag):
            problems.append("Tag %s already exists on origin." % tag)
        if run(root, "git", "ls-remote", "--heads", "origin", branch):
            problems.append("Branch %s already exists on origin." % branch)

    log = read(log_path)
    nl = "\r\n" if "\r\n" in log else "\n"
    log = log.replace("\r\n", "\n")
    body = unreleased_body(log)
    if not any(line.lstrip().startswith("- ") for line in body.splitlines()):
        problems.append("[Unreleased] has no '- ' entries. Add a line for each player-visible change first.")
    if problems:
        sys.exit("Not releasing:\n  - " + "\n  - ".join(problems))

    today = datetime.date.today().isoformat()
    new_log = re.sub(r"^## \[Unreleased\][^\n]*\n", "## [Unreleased]\n\n## [%s] - %s\n" % (a.version, today), log, count=1, flags=re.M)
    new_props = re.sub(r"^app\.versionName=\S+", "app.versionName=" + a.version, props, count=1, flags=re.M)
    entries = body.strip()

    print("Releasing %s (was %s) dated %s on branch %s" % (a.version, current, today, branch))
    print("Entries going out:\n%s" % "\n".join("  " + l for l in entries.splitlines()))
    if a.dry_run:
        print("\nDry run: nothing changed.")
        return

    # The gate runs before anything is edited: players bring their own Chummer data, so every data set we say we support must pass.
    if not a.skip_tests and not a.skip_data_tests:
        print("Running the full core tests on every supported Chummer data set (a few minutes each)...", flush=True)
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        import data_sets
        failed = data_sets.gate(a.chummer)
        if failed:
            sys.exit("Not releasing:\n  - " + "\n  - ".join(failed))

    run(root, "git", "checkout", "-b", branch)
    write(log_path, new_log.replace("\n", nl))
    write(props_path, new_props)

    if not a.skip_tests:
        gradle = os.path.join(root, "gradlew.bat") if os.name == "nt" else "./gradlew"
        print("Running the change log test...")
        out = subprocess.run([gradle, ":core:test", "--tests", "chummer.core.ChangelogTest"],
                             cwd=root, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, universal_newlines=True)
        if out.returncode != 0:
            run(root, "git", "checkout", "--", "CHANGELOG.md", "gradle.properties")
            run(root, "git", "checkout", "master")
            run(root, "git", "branch", "-D", branch)
            sys.exit("The change log test failed; the edits and the branch were removed.\n" + out.stdout[-2000:])

    run(root, "git", "add", "CHANGELOG.md", "gradle.properties")
    run(root, "git", "commit", "-m", "Release %s%s" % (a.version, trailer()))
    print("Committed on %s." % branch)

    pr_body = "Release %s. The change log entries going out:\n\n%s\n\nMerge, then tag: `python tools/release.py %s --tag`\n" % (a.version, entries, a.version)
    if a.push:
        run(root, "git", "push", "-u", "origin", branch)
        url = run(root, "gh", "pr", "create", "--base", "master", "--head", branch, "--title", "Release " + a.version, "--body", pr_body)
        print("Pull request opened: %s\nWhen it is merged: python tools/release.py %s --tag" % (url, a.version))
    else:
        print("Not pushed. When ready:\n  git push -u origin %s\n  gh pr create --base master --head %s --title \"Release %s\" --body-file <notes>\n"
              "When the pull request is merged: python tools/release.py %s --tag" % (branch, branch, a.version, a.version))


def tag_release(a, root, tag):
    """Step 2: tag the merged release commit on master and push the tag."""
    problems = []
    if run(root, "git", "status", "--porcelain"):
        problems.append("The working tree has uncommitted changes. Commit or stash them first.")
    if run(root, "git", "rev-parse", "--abbrev-ref", "HEAD") != "master":
        problems.append("Not on master. The tag goes on master after the release pull request is merged.")
    if problems:
        sys.exit("Not tagging:\n  - " + "\n  - ".join(problems))
    if not a.no_remote:
        run(root, "git", "fetch", "origin", "--tags", "--quiet")
        if run(root, "git", "rev-parse", "HEAD") != run(root, "git", "rev-parse", "origin/master"):
            problems.append("Local master differs from origin/master. Pull first (git pull --ff-only).")
        if run(root, "git", "ls-remote", "--tags", "origin", tag):
            problems.append("Tag %s already exists on origin." % tag)
    if run(root, "git", "tag", "--list", tag):
        problems.append("Tag %s already exists locally." % tag)
    declared = version_in(read(os.path.join(root, "gradle.properties")))
    if declared != a.version:
        problems.append("master says app.versionName=%s, not %s. Has the release pull request been merged?" % (declared, a.version))
    newest = newest_release(read(os.path.join(root, "CHANGELOG.md")).replace("\r\n", "\n"))
    if newest != a.version:
        problems.append("The change log's newest release is %s, not %s." % (newest, a.version))
    if problems:
        sys.exit("Not tagging:\n  - " + "\n  - ".join(problems))

    sha = run(root, "git", "rev-parse", "--short", "HEAD")
    print("Tagging %s at %s (%s)" % (tag, sha, run(root, "git", "log", "-1", "--format=%s")))
    if a.dry_run:
        print("\nDry run: nothing changed.")
        return
    run(root, "git", "tag", tag)
    run(root, "git", "push", "origin", tag)
    print("Pushed %s. The release workflow is now running: gh run list --limit 1" % tag)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version")
    ap.add_argument("--push", action="store_true", help="step 1: also push the release branch and open the pull request")
    ap.add_argument("--tag", action="store_true", help="step 2: after the merge, tag master and push the tag")
    ap.add_argument("--dry-run", action="store_true", help="check and report; change nothing")
    ap.add_argument("--root", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."), help=argparse.SUPPRESS)
    ap.add_argument("--skip-tests", action="store_true", help=argparse.SUPPRESS)
    ap.add_argument("--skip-data-tests", action="store_true", help="skip the full tests on every supported Chummer data set (slow; only for emergencies)")
    ap.add_argument("--chummer", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "chummer5a"), help="the chummer5a checkout at chummer-pin.txt")
    ap.add_argument("--no-remote", action="store_true", help=argparse.SUPPRESS)
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    parse_version(a.version)
    tag = "v" + a.version
    if a.tag and a.push:
        sys.exit("--tag is the step after the merge; it does not take --push.")
    if a.tag:
        tag_release(a, root, tag)
    else:
        prepare(a, root, tag, "release/" + a.version)


if __name__ == "__main__":
    main()
