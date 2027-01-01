@../phosh-toolkit/agents/core.md

# Android Translation Layer (Phosh fork)

Fork of [Android Translation Layer](https://gitlab.com/android_translation_layer/android_translation_layer)
(ATL, GPL-3.0). Goal: get specific Android apps running natively on the
owner's Phosh phone with ATL instead of Waydroid, and keep every fix
ready for upstream. Knowledge of this fork: [docs/index.md](docs/index.md).
Upstream's own documentation is in `doc/`.

## Branches

- `master` is identical to upstream `master`. Never commit to it; it is
  only updated from upstream (see [docs/fork-workflow.md](docs/fork-workflow.md)).
- `phosh` is the default branch: upstream plus this fork's files
  (`AGENTS.md`, `CLAUDE.md`, `docs/`) and fixes not yet merged upstream.
- Upstream does not know this fork's files. A fix meant for upstream is
  a commit that touches only upstream files, so it can be cherry-picked
  onto a branch from `master` for a GitLab merge request.

## Upstream style

Upstream code follows upstream's rules instead: `doc/CodeStyle.md`, the
clang-format check of their CI, and their commit message style
(`<area>: <what>`).

## Working on the phone

The owner's phone is their **daily driver**. The agent runs there as
the separate user `claude` without sudo or doas.

- Never try to get root, and never read or change other users' files or
  system settings. If a system package is missing, give the owner the
  exact install command.
- Build and install ATL and its dependencies into `~/.local`.
- Test apps in an own headless Wayland compositor, never in the owner's
  Phosh session; judge results from logs and screenshots.
- Never test with the owner's app data or logins (copies of
  `~/.var/app/<id>/data`, keyrings) unless the owner explicitly allows it
  for that app in the current session; use an empty app data directory.
- Builds are heavy: say before a long build so the owner can plug the
  phone in.
- Setup and test steps: [docs/dev-environment.md](docs/dev-environment.md).
- A session can end at any time: write findings and dead ends down after
  every step, as described in
  [docs/dev-environment.md](docs/dev-environment.md#parallel-agents-and-handoff).

## Working in a cloud session

- The container is Ubuntu on x86_64. Run `tools/cloud-setup.sh` first: the
  environment's own run stops before ART is built, and the second run
  finishes it. Then `meson setup builddir` and `meson test -C builddir`.
- ARM64 apps do not run there; what it can and cannot test:
  [docs/dev-environment.md](docs/dev-environment.md#cloud-sessions).

## Apps

- Google Play services APIs that work locally run. Apps' device-integrity
  and anti-tamper checks (Play Integrity, SafetyNet, RASP, the process
  environment) are owner-configurable, off by default, turned on per app by
  an environment variable (`ATL_GMS_STUB`, `ATL_FAKE_MAPS`, `ATL_TRACE_OPEN`).
  ATL's local GMS may report Google's signing certificate like microG, and
  may answer integrity/attestation locally; the responses are produced on
  the phone, without contacting Google's servers
  ([decision](docs/decisions/gms-local-only.md),
  [GMS compatibility](docs/gms-compat.md)).
- Status of every app tried, with the cause of each failure and the fix:
  [docs/apps.md](docs/apps.md). Check upstream's issue tracker for known
  reports before debugging an app.
- Work on an app in the order of
  [docs/app-bring-up.md](docs/app-bring-up.md): static gap and stub list
  first, then the stub log, then fixes, then a comparison with real
  Android. Do not trace or fix crash by crash before these ran.
- Keep each app's feature states in [docs/app-audit.md](docs/app-audit.md).

## Framework code

- Implement what Android documents, for every app. No package names, app
  names or version checks in `src/`; what one app needs differently is a
  general setting plus a line in `res/app-defaults.txt`
  ([app defaults](docs/app-defaults.md)).
- Fix a bug in the layer it is in (`Layout`, not every `View` that uses
  it).
- Behaviour that Android shows but does not document gets a comment
  starting with `QUIRK:` that says what Android does and how that is known
  (test on a phone, AOSP source, public report with link), and a
  conformance test where one is possible.
- A fix of behaviour that needs no screen comes with a test in
  `tests/conformance/` ([conformance tests](docs/conformance-tests.md)).
  Run `meson test -C builddir` before every pull request.
- A method that still does nothing after a change is named as such in the
  pull request ("Remaining gaps").
- If an app fails in its copy protection, DRM or anti-tamper library and
  not in a missing API, say so in [docs/apps.md](docs/apps.md) before
  working on it; disguises are the owner's choice per app.

## Upstream contributions

The owner wants to support upstream without burdening the maintainers
with AI-written work they did not ask for. The owner is not a developer
and must be able to stand behind everything sent in their name.

- Nothing goes upstream on the agent's initiative. The agent keeps
  fixes upstream-ready and may suggest one; the owner decides.
- Prefer a bug report (app, device, what fails, log excerpt, steps)
  with a pointer to the fix in this fork over an unasked merge request.
  Ask about larger features in an issue first.
- A merge request only when it is small, understood (the owner can
  explain it in one sentence), tested on the phone, and says that it
  came from Claude Code. One fix per merge request, at most one open at
  a time; the next waits until upstream has reacted.
- Review answers are written in the owner's words; the agent helps but
  does not supply text to paste verbatim.
- If the maintainers decline AI-assisted contributions, stop and keep
  the fixes in this fork.
- Merge requests go to GitLab from the owner's GitLab fork (`Xilance`);
  the owner opens them. Candidates, their status and the maintainers'
  answers: [docs/fork-workflow.md](docs/fork-workflow.md).

## Autonomy and merging

This overrides the shared rule "Do not merge; merging stays with the
owner" for this repository only. Every other repository keeps it.

- Work autonomously: do not ask the owner between steps and do not wait
  for confirmation. The owner follows progress in
  [docs/apps.md](docs/apps.md); keep it current after every fix.
- Merge your own pull requests into `phosh` yourself, as soon as ATL
  builds and the apps in [docs/apps.md](docs/apps.md) are not worse than
  before. Use a merge commit, never squash or rebase, so fix commits
  stay cherry-pickable for upstream.
- Never push to or merge into `master`.
- When something large blocks an app, record it with a size estimate
  in [docs/apps.md](docs/apps.md) and continue with other work. Things
  only the owner can do (system packages, decisions) go under "Needs
  owner" there; stop only when nothing is left without them.
