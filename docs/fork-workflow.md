---
type: Playbook
title: Fork workflow
description: Branches of this fork, updating from upstream on GitLab, how fixes go upstream as merge requests, and the fixes not yet upstream.
tags: [development, git, upstream, gitlab]
generated: { by: claude-code/2.1.312, at: 2026-10-28T08:15:00Z }
---

# Repositories

| Remote | URL | Role |
|---|---|---|
| `upstream` | `https://gitlab.com/android_translation_layer/android_translation_layer.git` | ATL itself, GPL-3.0 |
| `origin` | `https://github.com/nexumia-de/android_translation_layer` | This fork |

ATL's dependencies `art_standalone`, `bionic_translation` and
`libopensles-standalone` live in the same GitLab group
(`https://gitlab.com/android_translation_layer`). `art_standalone` and
`bionic_translation` are forked like this repository
([nexumia-de/art_standalone](https://github.com/nexumia-de/art_standalone),
[nexumia-de/bionic_translation](https://github.com/nexumia-de/bionic_translation)):
same branches, same sync workflow, fixes as commits on `phosh`. A fix
there reaches the phone through
[aports](https://github.com/nexumia-de/aports/blob/main/docs/repository.md#from-a-fix-to-the-phone).
`libopensles-standalone` is not forked; fork it the same way when a fix
needs it.

# Branches

- `master`: identical to upstream `master`, never committed to.
- `phosh` (default): upstream plus `AGENTS.md`, `CLAUDE.md`, `docs/`, the
  audit tools `tools/atl-gaps.py` and `tools/atl-stub-hits.py`, the
  [stub log](stub-log.md) (`tools/stub_log_gen`,
  `android.atl.StubLog`), and fixes not yet merged upstream. Work happens on branches from `phosh`
  and comes in by pull request.

# Updating from upstream

`.github/workflows/sync-upstream.yml` does this daily (02:17 UTC): it
mirrors GitLab's `master` into `master` and opens a pull request
`master` -> `phosh` when `phosh` lacks upstream commits. Merge it with
**Create a merge commit**; a conflict is resolved on a branch from
`phosh`. The same file is in the dependency forks. By hand:

```sh
git fetch upstream
git push origin upstream/master:master
git checkout phosh && git merge origin/master && git push
```

Merge, never rebase `phosh`: it is shared between sessions and devices.

Overlaps settled in the 2026-11-22 sync (upstream implemented what the
fork already had):

- Activity lifecycle callbacks: the fork's `performX()` wrappers stay;
  upstream's `dispatchActivity*` exports were dropped.
- TextToSpeech: the fork's spd-say engine stays; upstream's libspeechd
  file (`android_speech_tts_TextToSpeech.c`) is not built. Switching to
  it needs a progress listener and the modern `speak()` first.
- View drawable state: upstream's AOSP code replaced the fork's.
- CookieManager: the fork's jar stays, without the NewPipe hack.

Overlaps settled in the 2026-12-01 sync:

- EditText listeners: upstream's dispatch through `TextView`
  (`onTextChanged`, `onEditorAction`) replaced the fork's native
  per-listener code and its empty `TextView.onTextChanged()`.
- Fragments: upstream's transaction ops and lifecycle; the fork adds
  only the tag for `findFragmentByTag`.
- Location: upstream's AOSP `distanceBetween` replaced the fork's;
  the fork's `LocationManager` providers and `Geocoder` stay.
- `framework-res.apk`: upstream's apk with the fork's
  `resources.arsc` (round icon mask). Without `aapt` on the phone,
  swap that entry and fix its CRC in both zip headers.

Overlaps settled in the 2026-12-14 sync:

- Invisible widgets: upstream's rule (a view that is `INVISIBLE` or
  has alpha 0 is insensitive in GTK, Java views included) is taken on
  top of the fork's (opacity 1/255 for alpha 0 so it is still drawn,
  `can_target` off so touches reach the views below). A stopped
  activity's decor view (#308) is therefore insensitive while hidden;
  that loses no focus the activity stack did not already lose, since
  `GtkStack` hides the decor of a stopped activity anyway.
- `ViewGroup.LayoutParams` has no `weight` and `gravity` any more and
  every child is aligned with `GTK_ALIGN_FILL` (upstream). This
  replaces the fork's rule that ignored `layout_gravity` under parents
  with the Android layout manager, and the fork's
  `ViewGroup.setGravity` override and copy of both fields in the copy
  constructor are gone. `LinearLayout`, `FrameLayout` and the others
  keep their own fields.
- `Button.onTouchEvent`: upstream's "not clickable, not consumed"
  first, then the fork's Java click when another view covers the
  button for GTK (#295).
- `FragmentTransaction`: the fork's `atlMoveToState` (the fragment
  goes only as far as its activity) already covers upstream's removal
  of the immediate `onStart`/`onResume`.
- `ContentProvider.PipeDataWriter`: the fork's generic interface with
  `openPipeHelper` stays; upstream's empty one was dropped.
- `ViewGroup`: the fork's child drawing order (#304) stays; upstream
  still has an empty `setChildrenDrawingOrderEnabled`.
- Taken unchanged: PopupWindow content views dispatch touches in Java
  like the decor view, `SeekBar` leaves its touches to GTK, and the
  synthetic-event paths of `onTouchEventInternal` are gone.

# Sending a fix upstream

Upstream code follows upstream's `doc/CodeStyle.md` and clang-format
check, and their commit style `<area>: <what>`. A fix commit touches
only upstream files, so it applies on upstream's tree:

```sh
git checkout -b fix/<slug> origin/master
git cherry-pick <commit>
```

The owner (GitLab `Xilance`) pushes that branch to their GitLab fork
and opens the merge request there; the agent prepares the branch and
the text. Once upstream merged it, the next update from upstream brings
it back into `phosh`, and the commit drops out of
`git log origin/master..origin/phosh`.

The fork keeps every change. Upstream is **not** sent everything: the
owner does not want to flood the maintainers.

- The owner decides whether and which fix goes upstream; the agent only
  suggests. At most one merge request is open at a time; the next one
  waits until upstream has reacted to the previous one.
- One fix per merge request, never a batch. A large feature (like
  PackageInstaller) only after asking in an issue whether upstream
  wants it.
- Each text says where the fix comes from, what failed (app, log or
  stack trace) and how it was tested, in the owner's words, e.g.: "I am
  running Claude Code on my phone to install Android apps on Phosh. This
  is one finding: …". Optional last line, without asking for anything:
  "Other fixes found along the way are collected in
  https://github.com/nexumia-de/android_translation_layer (docs/apps.md),
  in case they are of interest; no need to look."
- Fixes in ATL's dependencies (`art_standalone`, …) go to that project's
  GitLab repository the same way.

# Mirror on GitLab

`.github/workflows/mirror-gitlab.yml` pushes `phosh` and `master` to the
owner's GitLab fork (`gitlab.com/Xilance/android_translation_layer`) on
every push, so upstream developers find this fork's work on GitLab. While
GitHub has no `master` (deleted with the merged sync pull request until
the next daily sync creates it again), only `phosh` is pushed. The sync's
own push starts no workflow, so GitLab's `master` follows with the next
push to `phosh` after it. The mirror uses a deploy key limited to that
project:

1. `ssh-keygen -t ed25519 -N '' -C atl-mirror -f atl-mirror`
2. GitLab fork: Settings, Repository, Deploy keys: add `atl-mirror.pub`
   with **Grant write permissions to this key**.
3. GitHub repository: Settings, Secrets and variables, Actions: new
   secret `GITLAB_DEPLOY_KEY` with the content of `atl-mirror`; then
   delete both files.
4. Actions, "Mirror to GitLab", Run workflow once.

Merge requests still come from a branch off `master` with only the fix
commits (see above); `phosh` on GitLab is for reading.

# Upstream candidates

Fix commits on `phosh` that are not upstream yet, as of 2026-10-28. This
is a record, not a sending plan. Status: `kept` (only in the fork),
`sent` (merge request link), `merged`, `declined`. Keep it current when
a commit is added, sent or merged.

| Commit | Size | Status |
|---|---|---|
| `wolfssljni: ignore freed sessions in setNativeTimeout` (art_standalone; patch in nexumia-de/aports `art_standalone/`) | 5 lines | merged 2026-11-03 ([art_standalone!50](https://gitlab.com/android_translation_layer/art_standalone/-/merge_requests/50), by Mis012) |
| `3c392697 main-executable: start launchers with an absolute /usr/bin/env` | 3 lines | kept |
| `86bb2de7 main-executable: keep --sdk-int in the launcher` | 2 lines | kept |
| `b40cd2a1 api-impl: Application: fall back to the literal android:label` | 15 lines | kept |
| `467311b9 api-impl: add Context.startForegroundService` | 5 lines | kept |
| `01084c1c api-impl: add RotateAnimation stub` | 16 lines | kept |
| `5071ca6b Path: draw arcs of 360 degrees and more as a full ellipse` | 26 lines | kept |
| `f01f23bb api-impl: add BounceInterpolator` | 55 lines | kept |
| `c42b09f6 api-impl: add vibrate(VibrationEffect), VibratorManager and CombinedVibration` | 100 lines | kept |
| `7d31932e api-impl: Html: parse tags and entities in fromHtml` | 108 lines | kept |
| `8ae0dd2b api-impl: start activities of other installed apps through their launcher` | 16 lines | kept |
| `888acc17 api-impl: implement PackageInstaller sessions on top of --install` | 680 lines | kept |
| `Make libcore's own lambdas work` (art_standalone: `LambdaMetafactory` and ART's bootstrap arguments; patch in nexumia-de/aports `art_standalone/`) | 250 lines | kept |
| `Add __register_atfork and __strncat_chk` (bionic_translation; patch in nexumia-de/aports `bionic_translation/`) | 13 lines | kept |
| `api-impl: ConnectivityManager: report the network as validated` | 2 lines | kept |
| `api-impl: StorageManager: add getAllocatableBytes and allocateBytes` | 10 lines | kept |
| `api-impl: PackageManager: let apps that request package installs install` | 5 lines | kept |
| `api-impl: keystore: AES/GCM cipher with 12 byte IVs for keystore keys` | 170 lines | kept |
| `api-impl: add Context.getAttributionSource` | 45 lines | kept |
| `Install split APKs` | 110 lines | kept |
| `api-impl: PackageInstaller: pass the installer's --sdk-int on` | 4 lines | kept |
| `Vibrator: vibrate through feedbackd's haptic interface` | 70 lines | kept |
| `View: a requested layout holds back the main queue's messages until it ran` | 80 lines | kept |
| `Activity: pause and resume an open activity around onNewIntent` | 20 lines | kept |
| `api-impl: add Android 11's APK Signature Scheme v2 and v3 verifier` and `ApkSigners` (verified signers for installs) | 3200 lines (AOSP, unchanged) + 150 | kept |
| `e8a04b61 api-impl: implement Drawable levels and ImageView.setImageLevel` (Gadgetbridge aborted after pairing) | 40 lines | kept |
| `912c216f api-impl: make Intent cloneable, add Activity up navigation` (Gadgetbridge: every sync and Find device failed; up button aborted) | 25 lines | kept |
| `2448e67c api-impl: load interpolators from XML instead of returning null` (Material progress bars aborted the app) | 40 lines | kept |
| `3755db41 api-impl: add android.util.LogPrinter` (androidx GridLayout aborted the app) | 20 lines | kept |
| `api-impl: apply color filters of every kind, not only PorterDuff SRC_IN` (HeliBoard's keyboard white in dark style) | 230 lines | kept |
| `api-impl: color filters and tints for bitmaps, nine-patches and color drawables` (same) | 250 lines | kept |
| `api-impl: DrawableContainer: pass color filter, tint, state and level on to the current child` (same) | 110 lines | kept |
| `api-impl: ImageView and LayerDrawable: apply color filters and tints` (same) | 90 lines | kept |
| `api-impl: Canvas: matrix calls on a canvas without bitmap` (HeliBoard aborted after a long press) | 10 lines | kept |
| `api-impl: MediaPlayer: open the GStreamer pipeline on first use, release it after playback` (a pipeline, GL context and 7 threads per sound effect at start; #118) | 110 lines | kept, untested |
| `linker: write-protect code segments again after relocation` (bionic_translation; app library code stayed `rwxp` on 64-bit because the range was kept in 32-bit fields; nexumia-de/bionic_translation#7) | 25 lines | kept |
| `libcore: add Java 9's collection factories and Objects checks (API 30)` (art_standalone; backport of AOSP's 72d94d47ac32) | 3100 lines (AOSP, unchanged) | kept |
| `libcore: add the covariant *Buffer methods (API 29)` (art_standalone; AOSP's d708f23a17ac, written out because dx does not know `@CovariantReturnType`) | 330 lines | kept |

Commit ids are those on `phosh`; cherry-pick them from there.

# Where upstream stands (2026-11-08)

Checked on GitLab before choosing the next merge request. A fix that
meets what the maintainers are working on, with an app they can test,
is easier for them to judge than one for an app with other open
problems (HeliBoard, for example).

- **AI stance.** In [issue #32](https://gitlab.com/android_translation_layer/android_translation_layer/-/issues/32)
  Mis012 (2025-01) does not want to review patches whose author has not
  read and understood all of the code, and would trust AI only with
  stubs. julianwi (2026-10): AI was never forbidden and helps with
  debugging, but AI code is usually a proof of concept. Useful patches
  must be extracted, follow the code style, and classes copied from
  AOSP keep their licence header and name the source commit in the
  commit message. Our first merge request (art_standalone!50) was a
  small, understood bug fix, and it was merged.
- **What not to do.** One contributor sent about a dozen AI-written
  merge requests in August 2026 (!294–!304). Most were closed, and the
  stubs came in later as one bundle (!349). This is the flood the
  owner wants to avoid.
- **Active work.** Daniels Šatcs (shatz.dan): microG login, AccountManager,
  ContentProvider, sync adapters, Binder/Parcel, Play Services
  signatures. His open
  [!351 "Parse v2/v3 APK signatures"](https://gitlab.com/android_translation_layer/android_translation_layer/-/merge_requests/351)
  (Google Keep needs GMS's certificate; his `ApkSigningBlock` is
  "vibe coded", in his words) overlaps our
  `PackageParser: read the signer from APK Signature Scheme v3/v2 blocks`
  and the AOSP verifier. Julian Winkler: Compose, MapLibre, CoMaps,
  WhatsApp, performance. jlucfarias: NinePatchDrawable, popups, Aegis.
- **Overlaps with our candidates.**
  - Lambdas (art_standalone): in
    [issue #95](https://gitlab.com/android_translation_layer/android_translation_layer/-/issues/95)
    Mis012 says the fix is building ART with d8, which desugars
    lambdas (`d8` branch in art_standalone). Our runtime fix goes
    another way; do not send it.
  - APK signatures: test !351 on the phone with our install flow, and
    point to the AOSP verifier we use, instead of sending a competing
    merge request.
  - The WhatsApp stub issues #96–#102 are all in `master` now (!349).

# Open questions

- Do the ATL maintainers accept AI-written merge requests? Not asked
  separately; the first merge request (art_standalone, 2026-10-28) says
  that it came from Claude Code. Record their answer here.
  2026-11-03: Mis012 merged
  [art_standalone!50](https://gitlab.com/android_translation_layer/art_standalone/-/merge_requests/50),
  which said it was written with Claude Code. That is not a general
  yes; keep each merge request small and disclosed.
- Some rows in the candidate table may be outdated: upstream has added
  some of the same APIs since (for example `RotateAnimation`). Check each
  commit against `origin/master` before suggesting it.
