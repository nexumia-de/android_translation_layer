# Directory Update Log

## 2026-12-01
* **CoMaps navigation** (#234): tested Ortung → Köln Süd → Route to → pedestrian → Start in a hidden cage with an empty data dir and a fake `org.freedesktop.portal.Location` on a private session bus that walks a foot route (owner's request: CoMaps as navigation app). Three gaps: `CompoundButton`/`RadioButton`/`CheckBox` dropped `setOnClickListener` (CoMaps switches the router in the radio buttons' click listener, so the travel mode never changed); `Notification.Builder.setColorized` and other API 24–28 builder methods were missing, so `NavigationService` threw at navigation start and the app froze; a `ProgressBar` subclass with its own `onDraw` (CoMaps' route progress) was never drawn, because the wrapper did not know the Java object and GTK's bar covered it. After the fixes the whole walk works incl. reroute and arrival; DB Navigator and mydealz unchanged. Open: voice guidance needs speech-dispatcher, which neither the GNOME runtime nor the phone has ([app status](apps.md)).

## 2026-11-28
* **Claude, next accessibility gap**: the owner's Claude app aborted about 5 minutes after start with `NoSuchMethodError: View.getAccessibilityNodeProvider()` during a Compose composition, the same kind of gap as `notifySubtreeAccessibilityStateChanged` (2026-11-27 (2)). Added it (null, as on Android while no accessibility service is attached) together with the other `View`/`ViewGroup`/`ViewParent` accessibility members whose names occur in the app's dex and that ATL lacked, so the app does not stop at the next one ([app status](apps.md)).

## 2026-11-27 (9)
* **Keystore and confirming the owner** ([keystore-auth](keystore-auth.md)): owner's request "as secure as it gets" (integrity/attestation are owner-configurable, see the [decision](decisions/gms-local-only.md)). Keys come back as keystore keys whose material only the keystore's own Cipher, Signature, Mac and KeyAgreement use (`getEncoded()` null, as on Android); every key carries its authorizations, which those operations enforce: purposes, user authentication per use or within a time, unlocked device, invalidation by a new fingerprint, random IVs. `BiometricPrompt` confirms with the fingerprint (fingerprintd, checked by the permission service on the host, one attempt per call) or the password (polkit action `de.nexumia.atl.confirm-credential`, Phosh's prompt); `BiometricManager` and `KeyguardManager` report the real state. Honest answers: `KeyInfo` says software, StrongBox throws `StrongBoxUnavailableException`, no attestation. AES CBC/CTR/ECB, HMAC SHA-1 to SHA-512, ECDH, RSA signatures, `KeyProtection` imports, aliases and creation dates are new; AES keys get the size the app asks for (192 bit before). Entries stored earlier keep working without authorizations. `tools/keystore-test.sh` checks the rules on a desktop JDK (43 checks); on the phone a fingerprint press unlocked a per-use key through `BiometricPrompt` (password path untested until the host package installs the polkit policy). Keystore RSA takes all of Android's paddings, so stored RSA keys of installed apps keep working. Starting point: VR SecureGo plus and Revolut, which still refuse ATL's process before using the keystore.

## 2026-11-27 (8)
* **Bumble filter sheet scrolls** (#215, #218): the preferences popup is Material3's Compose `ModalBottomSheet` in its own dialog window inside a `BottomSheetBehavior` modal. Two ATL gaps: `View` had no nested scrolling (`isNestedScrollingEnabled()` always false, `startNestedScroll`/`dispatchNested*` missing, `ViewGroup.onNested*` threw), so the behavior took every drag (#215, as in AOSP). Then the list scrolled but kept showing the old picture: Compose tells the parent about moved layers with `onDescendantInvalidated` (API 26+), which was empty in `ViewGroup`, so nothing redrew; taps hit the moved items. With a mouse this never showed, because hover events redraw; only touch on the phone exposed it (#218 queues the target's GTK widget). Diagnosis took a touch trace on the phone (`ATL_DEBUG_TOUCH`, debug branch `claude/bumble-touch-debug`, not merged). Open: a quick fling down may move the whole sheet sooner than on Android (owner's impression, not compared).
* **Crunchyroll cast icon and Caption Style** (#217): PNG resources were drawn at their pixel size; Crunchyroll ships its cast icons only in the xxhdpi split, so the cast button was three times too big. `BitmapDrawable` now sizes from the resource density. Playback settings offer "Caption Style" only if `Settings.ACTION_CAPTIONING_SETTINGS` resolves (`queryIntentActivities`); ATL resolves it and shows Android's caption preferences (show captions, text size, style presets) as dialogs, read by `CaptioningManager`. `Intent.resolveActivity` now asks the `PackageManager` for implicit intents, as in AOSP. Checked headless: cast icon normal, Caption Style opens the dialog; DB Navigator unchanged.
* **Engine with bionic_translation#7** (#216): app library code is write-protected after relocation again (see (7)).

## 2026-11-27 (7)
* **VR SecureGo plus, blocked by its protection**: SecureGo plus 4.4.4 (Volksbanken/Raiffeisenbanken TAN app, installed through Aurora Store) closes without a window or Java exception, exit status 101. Under strace (headless, the owner's installed Flatpak) its protection library `libfiduciagad_securego_vr.so` (obfuscated, only `JNI_OnLoad` exported, loaded from the `n.*` Application base class, three isolated service processes with random names) reads `/proc/self/maps` right after loading and exits with no other system call in between; a diagnostic engine showed no `getenv`, property or `dlsym` calls before that. The process layout is not Android's, so the protection refuses; disguising the process so it passes is owner-configurable (`ATL_FAKE_MAPS`; on 2026-11-28 it got past the `/proc/self/maps` read, see [apps.md](apps.md)). On the way: bionic_translation left the code of every app library writable on 64-bit (`rwxp` in `/proc/self/maps`, Android has `r-xp`), because the range to protect again was kept in 32-bit fields; fixed in nexumia-de/bionic_translation#7 and pinned here. SecureGo still exits after that fix ([app status](apps.md)).

## 2026-11-27 (6)
* **Crunchyroll player like on Android** (#213): views kept only one `OnAttachStateChangeListener` and called them from `onAttachedToWindow` (now a list, dispatched like Android), so the watch screen's presenter never bound and the player stayed full screen in portrait. `ViewPropertyAnimator` kept `withEndAction` for later animations and ran it on cancel: the controls vanished right after a tap. `SeekBar` tells its listener about `setProgress` from code (elapsed time) and takes the colours of a progress drawable; `AbsSeekBar.setThumbOffset`; `ViewGroup.setLayoutAnimation` (settings); `NinePatchDrawable` has an intrinsic size, padding and the resource's density (AppCompat's switch was 0 wide). **Landscape on a phone:** an activity asking for landscape in a portrait window is shown turned by 90 degrees (`AtlRotateBox` around the window content, GTK maps input), with a landscape `Configuration` and `Display.getRotation()` 90. DB Navigator checked before/after.

## 2026-11-27 (5)
* **Widevine** (#210): `MediaDrm` supports Widevine through the Widevine CDM of Chrome/Firefox when it is installed ([Widevine](widevine.md)); audio samples are decrypted, video samples decrypted and decoded inside the CDM, as Crunchyroll's video keys may only be used there. Crunchyroll plays. Also: `MediaRouter` with routes and callbacks (show page, #209), `<clip>` drawables and a `MediaSession` null check (player, #209), `SectionIndexer` methods ("All Anime"). `Activity.isChangingConfigurations` is true during `recreate()` (#211, Bitwarden).

## 2026-11-27 (4)
* **Crunchyroll main screen, round pictures, Bitwarden** (#207): after login Crunchyroll stayed black (`CaptioningManager.getUserStyle`), then died natively because `Bitmap.getPixels` called `exit(1)` for any part of a bitmap (so did every `getPixel`). Its round profile picture was square: Compose draws through views as layers in ATL and clips round shapes with `View.setClipToOutline` and `ViewOutlineProvider.getOutline`, which were empty or missing; views drawing through Java now clip to their outline. `drawBitmap` honours Porter/Duff modes through GTK 4.22's composite node (Glide's `circleCrop`). Bitwarden (minSdk 29, F-Droid at SDK 26 calls it incompatible) installed from its repository APK: welcome and login screens after `View.setFilterTouchesWhenObscured`, `BiometricManager`/`BiometricPrompt` (no hardware) and the clipboard additions. Gap lists: the engine Flatpak's framework jars hold no dex, so `tools/atl-gaps.py` needs `--framework` with the host package's jars (`/usr/lib/java/dex/...`) ([app status](apps.md)).

## 2026-11-27 (3)
* **F-Droid, adding a repository** (#205): after the paste fix the owner's next try aborted in `RepoAdder.hasDisallowInstallUnknownSources` (`UserManager.hasUserRestriction` missing); added with `getUserRestrictions`, nothing is restricted. Headless with the new engine: the Bitwarden repository (opened as `fdroidrepos://` link) was fetched and added, and Paste filled the URL field. Pitfall for headless clipboard tests: the cage has no keyboard, so Wayland sends no clipboard to the app; keep a virtual keyboard alive (`wl-pointer key Shift_L wait 20000 &`) while setting it with `wl-copy` and pasting ([app status](apps.md)).

## 2026-11-27 (2)
* **Crunchyroll, Revolut, Claude, F-Droid** (#203): Crunchyroll refused to start ("incomplete") because `ApplicationInfo.splitSourceDirs` was never set, then aborted on `WebView.loadUrl(String, Map)`, and stayed on its login page because ATL only called `shouldOverrideUrlLoading(WebView, String)`. Revolut needed `__system_property_foreach` in bionic_translation (#6) and then stops in DexProtector's tamper check (owner-configurable via environment disguise, off by default). Claude aborted on `ViewParent.notifySubtreeAccessibilityStateChanged`. F-Droid's paste button in "Add repository" did nothing because `ClipboardManager` could only write: it now reads GDK's clipboard (asynchronously, kept for the synchronous Android calls) ([app status](apps.md)).

## 2026-11-27
* **CoMaps, all screens**: went through main map, search (history, categories), favorites, layers, main menu, settings (appearance, interface, data management, Night Mode dialog), downloader, place page, route planning with its error dialog, About, add place, in the headless display with a CI build swapped into the installed Flatpak and a view tree dump (debug branch `claude/comaps-debug`, not merged). Fixed: children of a view with `android:theme` got the inflater's context, not their parent's (white toolbar icons were black); a 0-wide view drew a GtkLabel's ellipsis; `EditText.setTextSize`, `TextView.setCompoundDrawablePadding` were empty; `ImageButton` ignored its scale type (toolbar arrows stretched); GTK's frame under `Button`; check boxes, radio buttons and seek bars in GTK's colours instead of the app's tints (`MaterialCheckBox` only exposes its tint through `getButtonTintList`; the GTK theme needs the `background` shorthand); a GTK switch under AndroidX `SwitchCompat`, which draws itself and reserves its room as compound padding; `<animated-selector>` loaded as nothing (switch thumb, list radio buttons; now `AnimatedStateListDrawable` without animated transitions); `StateListDrawable` items without the theme (magenta radio buttons); `CheckedTextView` not `Checkable` and without `state_checked`; radio buttons with an icon as button drawable (travel modes) showed GTK's indicator; `SimpleExpandableListAdapter` missing (routing error dialog aborted). Scrolling a `ScrollView` headless needs keys (`wl-pointer key Page_Down`): GTK scrolls on touch, not on pointer drags ([app status](apps.md)).

## 2026-11-26
* **CoMaps looks like on Android**: compared with CoMaps' own Play/F-Droid screenshots in the headless display (installed Flatpak, engine of #200). Four causes, four commits: `Paint.getStrokeWidth` returned 1 for a hairline, so `MaterialShapeDrawable` drew a black outline around every map button (and the zoom buttons came out striped); `ImageView.setImageTintList` went through `setImageDrawable`, which `FloatingActionButton` skips for the same drawable, so `app:tint` never reached the layers icon (white on white); `GskCanvas.drawPath` painted `ShapeableImageView`'s white `DST_OUT` corner mask over the image, hiding the main menu's icons (paths with `CLEAR`/`DST_OUT` are now skipped, as `drawRect` already skips transfer modes); GTK's button background and shadow showed as a second shape behind each `ImageButton`. DB Navigator's booking screen unchanged with the new Java part. The CSS change was tested as an equivalent user stylesheet in the app's sandbox, not with a native build ([app status](apps.md)).

## 2026-11-22
* **#118 base cost**: The measurements A to G, the RAM view and the transparent huge pages analysis of the second phone session (2026-11-09) were on a branch without a pull request; now merged into the docs ([performance](performance.md)). R1 implemented: ATL turns transparent huge pages off for its process (`src/main-executable/memory.c`, `ATL_TRANSPARENT_HUGE_PAGES=1` to keep them), checked only with a test program in the cloud. What needs the phone, including the A/B before the merge, is in [owner checks](owner-checks.md).

## 2026-11-19
* **FAIRTIQ login, hCaptcha**: after Continue on the email page FAIRTIQ shows hCaptcha's Compose dialog with a WebView; it stayed black. Three causes: the wrapping dialog was allocated 0x0 once and from then on measured with that (`oldWidthMeasureSpec` was overwritten; the default from `Dialog.show()` now stays), `requestLayout` never reached Compose's `AndroidViewsHandler.requestLayout()` (now called through the parents, `cleanupLayoutState` implemented), and the WebView's wrap_content height came once after loading from a page of height:100% (now reported by the page script on every change). Checked for regressions: Duolingo and DB Navigator start screens unchanged.
* **FAIRTIQ start**: FAIRTIQ 7.6.20 aborted in `Application.onCreate` on a `null` `usagestats` service and then waited on the main thread for a Bluetooth dialog that `checkPermission` opened. `checkPermission` and `hasSystemFeature` for Bluetooth now check BlueZ without asking; `usagestats`, `MediaDrm` (no scheme), `TaskStackBuilder` and the members the app's own code uses at start were added. Headless it reaches onboarding, login and the email page ([apps](apps.md)).

## 2026-11-15
* **DB Navigator current journey and ticket**: With the owner's logged-in data (headless), the current journey bar stayed without text because ATL's view animations never reported repeats, and the ticket's QR code was covered at the top by a page included as gone, because `<include android:visibility>` was ignored. Both fixed ([apps](apps.md), DB Navigator 22 and 23). [Development environment](dev-environment.md): testing a logged-in Flatpak app headless with `tools/portal-secret-forward.py`, and Java-only test builds in a Flatpak.

## 2026-11-13
* **Duolingo 6.104.5 start**: After `android.util.Range` (#138) it exited on the welcome screen as soon as ExoPlayer started: `ActivityManager.isRunningInTestHarness`, the API 29 `MediaCodecInfo` queries and the `AudioTrack` session, offload, routing and `PlaybackParams` methods were missing, and `AudioTrack.write(ByteBuffer)` called `array()` on direct buffers. Added together from the static gap list (`tools/atl-gaps.py`, about 1,300 entries for this version). The welcome screen now stays open on the phone, but taps did nothing and with `ghax.jar` in place the app later died with SIGSEGV in Rive's native `CommandQueueJNIBridge.cppCreateListeners` (the owl animation, Rive's GL renderer; `EGL14.eglGetError` is missing too). Play Integrity now answers "Play Store not installed" (-2), the case in which Duolingo lets the login through ([Duolingo login](duolingo-login.md)). Not usable yet ([app status](apps.md)).

## 2026-11-08
* **Duolingo login**: Public reports and a logcat from /e/OS show that Duolingo's login API answers `401` to a bad Play Integrity verdict and the app shows "Wrong username or password" for it; devices with a Play Store that fails the check (microG, upstream ATL's GMS stub) are rejected, devices without any Play Store are let in. So the headless result of 2026-10-31 (stub on) was ambiguous, and with the stub off since 2026-11-02 the email login should work; fallback is the password reset requested and opened inside the app, which logs in without the check ([Duolingo login](duolingo-login.md)). Not tested on the phone (not reachable). Four forum hosts added to the cloud environment and the [hosts table](dev-environment.md#required-hosts).
* **Update**: `AGENTS.md` imports only `agents/core.md` from phosh-toolkit instead of its whole `AGENTS.md`, so the GTK app rules and the list of rules that do not apply are gone (toolkit decision "lean agent rules", to use fewer tokens per session).

## 2026-10-28
* **Creation**: Fork of ATL on GitHub (`nexumia-de/android_translation_layer`, `master` = upstream, default branch `phosh`). [Fork workflow](fork-workflow.md), [development environment](dev-environment.md) for the owner's phone as test device, and an empty [app status](apps.md) list. `AGENTS.md` names which shared phosh-toolkit rules apply to this fork. On the owner's request the agent works autonomously and merges its own pull requests into `phosh` (merge commits, never `master`); [app status](apps.md) has a "Needs owner" list for system packages and decisions.
* **Phone setup**: First session on the owner's Fairphone 6 (Nura edge). [Development environment](dev-environment.md) records the device, the system packages (including the `libunwind-dev` workaround for the `llvm-libunwind` conflict and JDK 17 for `tools/jni_upcall_gen`), the build into `~/.local` with `tools/phone-setup.sh`, the run environment, the headless cage display with `tools/headless-shot.sh`, GitHub access and the hosts tested from the phone. [App status](apps.md): Blokish from F-Droid as smoke test (`partly`), after the fix `api-impl: add RotateAnimation stub`. The owner then removed Alpine's ATL packages; the smoke test is unchanged without them.
* **Chooser**: First app of the owner's, `com.uravgcode.chooser` 1.5.0 from F-Droid: starts and shows its onboarding after `api-impl: add BounceInterpolator` and `api-impl: Html: parse tags and entities in fromHtml` ([app status](apps.md)). `wlrctl` requested for input in the headless display ([development environment](dev-environment.md)).
* **Input in the headless display**: `tools/wl-pointer` taps and swipes through one virtual pointer (`wlrctl` drops clicks), used by `tools/headless-shot.sh -x`. Chooser now works through onboarding, main screen and a held finger after `Path: draw arcs of 360 degrees and more as a full ellipse` ([app status](apps.md), [development environment](dev-environment.md)).
* **Package for the owner**: ATL from `phosh` is packaged in the new central repository [nexumia-de/aports](https://github.com/nexumia-de/aports) (`apk.nexumia.de`, tag `@nexumia`) instead of an `alpine/` directory here ([development environment](dev-environment.md)).
* **Chooser on the phone**: The owner installed `android-translation-layer@nexumia` and tried Chooser with several fingers; it aborted after picking one, because `Vibrator.vibrate(VibrationEffect)` was missing. Fixed by `api-impl: add vibrate(VibrationEffect), VibratorManager and CombinedVibration` ; the owner confirmed it on the phone ([app status](apps.md)). [Development environment](dev-environment.md) now describes tests with the owner on the real screen.
* **Installing apps with F-Droid**: F-Droid 2.0.2 installs, lists and uninstalls apps in ATL (headless, with Chooser): `PackageInstaller` sessions run `--install`, `getInstalledPackages` lists `_installed_apks_`, `ACTION_DELETE` asks and uninstalls. F-Droid needs `--sdk-int 26` and `-w 360 -h 720`, which `--install` now keeps in the launcher; art_standalone's wolfssljni needs a backport against a crash ([installing apps](installing-apps.md), [app status](apps.md)).
* **Launchers and Open**: Launchers made by `--install` could not start through D-Bus activation (bare `env` in the service file); they now use `/usr/bin/env`, older launchers need the app installed again. F-Droid's **Open** starts the other app with `gtk-launch` ([installing apps](installing-apps.md)).
* **Upstream candidates**: [Fork workflow](fork-workflow.md) lists the fix commits not yet upstream and their status, and how merge requests are written. The owner does not want to flood the maintainers: they decide what is sent, one merge request at a time.
* **How upstream is supported**: `AGENTS.md` records the owner's rules for working with the ATL maintainers: nothing sent on the agent's initiative, bug reports preferred, merge requests only small, understood, tested and disclosed, one at a time ([fork workflow](fork-workflow.md)).
* **Aurora Store and DB Navigator**: Aurora Store 4.8.4 installs DB Navigator 26.20.0 from Google Play into ATL (headless): split APK installs, the store's `--sdk-int` passed on, a validated network for WorkManager, `StorageManager.getAllocatableBytes`, the install permission, 12 byte GCM IVs for keystore keys (Tink) and `Context.getAttributionSource`. DB Navigator also needed two runtime fixes outside ATL, now patches in nexumia-de/aports: lambdas inside libcore (`java.time`) in art_standalone, and `__register_atfork`/`__strncat_chk` in bionic_translation. It runs to its journey search form; a search on the phone is still to be tried ([installing apps](installing-apps.md), [app status](apps.md), [development environment](dev-environment.md)).
* **DB Navigator phone test**: the "Needs owner" entry points at nexumia-de/aports pull request #6, which brings the Aurora fixes to the phone; the gaps no longer list split APKs or the wolfssljni fix as missing from the phone's packages ([app status](apps.md), [installing apps](installing-apps.md)).
* **Typing in Compose text fields**: F-Droid aborted on the phone at the first key typed into its search field: Jetpack Compose text fields call `InputDevice.getKeyboardType()` for every key event, which ATL lacked. It now reports an alphabetic keyboard, since GTK delivers typed text, also from the on-screen keyboard, as keys ([app status](apps.md)).
* **App cache per user**: `Context.getCacheDir()` was `/tmp/atl_cache/<package>` for every user, so when a second user ran the same app it could not write its cache (F-Droid: `IOException` in `File.createTempFile`, no app list). It is now `$XDG_CACHE_HOME/android_translation_layer/<package>` (default `~/.cache`) ([installing apps](installing-apps.md)).
* **Launchers without a dialog, uninstall from the app grid**: outside Flatpak `--install` writes the launcher and its icon itself instead of going through the portal, whose GTK "Create Application" dialog asked again after the user had chosen to install in the store. The launcher gets an **Uninstall** action, shown on a long press in Phosh's app grid: it asks first and removes the APK, data, cache, D-Bus service and launcher without starting the app ([installing apps](installing-apps.md)).
* **Launchers on dbus-broker**: on the phone a newly installed app did not start from its launcher and the Uninstall action did nothing: dbus-broker reads D-Bus service files only on `ReloadConfig`, which ATL now calls. `--install` also no longer crashes on exit (SIGSEGV in the JIT thread from `exit()` cleanup), which app stores would have taken as a failed install ([installing apps](installing-apps.md)).
* **Dialogs as layers, outline clipping**: Android dialogs are layers over the activity in the app window (a `GtkOverlay` with a dimmed scrim) instead of their own windows, which got a title bar and, under phoc on the phone, the accent colour around them. RenderNode clips to path outlines (Compose shapes with unequal corners; the empty menu of Aurora Store) and to rounded rectangles; `Path.isConvex()` says true. ViewTreeObserver no longer exits when a dialog has no frame clock yet (Aurora closed after onboarding). `DevicePolicyManager` answers that no app is device or profile owner. Headless tests can run under phoc ([development environment](dev-environment.md), [app status](apps.md)).

## 2026-10-29
* **DB Navigator login and dark mode**: Log in did nothing, as `startActivityForResult` ignored the app's own implicit action `START_LOGIN`; it now opens the login page. In dark mode the app showed white text on light backgrounds: AppCompat's configuration context (`uiMode` -1) switched the AssetManager shared by all Resources; Resources with another configuration get their own now ([app status](apps.md)).
* **Aurora Store's installer permission**: reinstalled by opening its APK file, Aurora lost `--sdk-int 26`, ran at its minSdk 21 and asked `Settings.Secure.install_non_market_apps`, unknown to ATL, so it showed "Permission required" on the phone. ATL answers 1 now, and an update or reinstall through the install page keeps the installed launcher's `--sdk-int` ([installing apps](installing-apps.md#aurora-store)).
* **Sharp app icons**: the install page and launchers used the PNG icon for ATL's own density (48 px) and scaled it up blurry; `get_app_icon_path()` now takes the xxxhdpi one ([installing apps](installing-apps.md#opening-an-apk-file)). Launchers made before keep their old icon until the app is installed again.
* **Opening an APK file asks to install it**: a hidden launcher handles `application/vnd.android.package-archive` with the new `--install-ask`, a libadwaita page (icon, name, version, install/update/reinstall, refusing an older version or another signer) in its own window, then Open or Done. The launcher's uninstall question uses the same page instead of a `GtkAlertDialog` that sat in the top left corner. ATL now builds with `libadwaita-dev` ([installing apps](installing-apps.md), [development environment](dev-environment.md)).
* **Upstream sync and dependency forks**: `.github/workflows/sync-upstream.yml` mirrors upstream `master` daily and opens a pull request into `phosh`. `art_standalone` and `bionic_translation` are forked the same way; their fixes (wolfssljni, lambdas, `__register_atfork`, `__strncat_chk`) are commits there instead of patches in aports ([fork workflow](fork-workflow.md)).
* **Uninstalling from Aurora Store, and Aurora seeing uninstalls**: Aurora's **Uninstall** (`startActivity` with `ACTION_UNINSTALL_PACKAGE`) opened GNOME Software through `xdg-open`; it now runs the launcher's Uninstall action, the same page as in the app grid. An app uninstalled from the app grid stayed "installed" in a running Aurora until its restart; ATL now watches `_installed_apks_` and broadcasts `ACTION_PACKAGE_ADDED`/`REMOVED` for changes made by other processes ([installing apps](installing-apps.md)).
* **Hardening roadmap**: [hardening roadmap](hardening-roadmap.md) with threat model, the current access of apps (no sandbox, `requestPermissions` unhandled, host writes from the app process, keyring and ALSA reachable) and eight phases from a permission store with Android-like dialogs to bubblewrap, a filtered D-Bus proxy, portals, seccomp, Landlock and APK signature checks. Proposed decision: [per-app bubblewrap sandbox started by ATL](decisions/app-sandbox.md).
* **Hardening plan switched to Flatpak**: on the owner's choice the [hardening roadmap](hardening-roadmap.md) now runs every Android app as its own Flatpak (`de.nexumia.atl.<package>`), generated on the phone by a host-side installer and broker, on an ATL engine built for Flatpak; ATL's own bubblewrap sandbox is dropped. New: status table per phase, escape test APK from phase 0 on, prototype as go/no-go. The [decision record](decisions/app-sandbox.md) is rewritten accordingly (still proposed).
* **DB Navigator login redirect and progress box**: the browser's redirect `dbnav://dbnavigator.bahn.de/login?code=…` opened a new main activity, so the login never finished; intent filters now match host and path, and a URI opened in the running app goes to the best matching activity, an open singleTask one through `onNewIntent`. Dialogs use their theme; non-floating ones fill the window, so the "Please wait" box is no longer a few letters wide. Still open: the black screen behind translucent activities and the app's own fonts ([app status](apps.md)).
* **App Flatpaks, first steps**: phase 0 facts of the [hardening roadmap](hardening-roadmap.md) (user namespaces, Flatpak 1.18.4, GNOME 50, portals 1.22.1, no Landlock) in [dev-environment.md](dev-environment.md#app-flatpaks). Prototype: Chooser generated as its own Flatpak from upstream's Flathub base app runs sandboxed up to `onResume`, then hits an asset bug fixed only in the fork. New tools in `flatpak/`: the engine manifest built from this checkout and the dependency forks, `make-app.sh` (APK to installed Flatpak) and `escape-test.sh` (18 escape attempts, all blocked).
* **First app in its own Flatpak on the fork's engine**: `flatpak/de.nexumia.atl.BaseApp.yml` builds on the phone (libportal and the `jni_upcall_gen` Java libraries added, build state off the `/tmp` RAM disk); Chooser generated from it with `flatpak/make-app.sh` runs sandboxed through its onboarding, and `flatpak/escape-test.sh` blocks all 18 escape attempts ([hardening roadmap](hardening-roadmap.md), phases 0, T and 1).
* **Chooser as Flatpak on the real screen**: the owner installed the generated Chooser from a bundle and confirmed it runs and chooses with several fingers; the escape test passes as their user. No vibration (the sandbox hides `/dev/input`, ATL must use feedbackd) and no sound (no audio socket; audio playback needs no permission on Android, so the [hardening roadmap](hardening-roadmap.md) now grants it by default).
* **Engine in CI**: `.github/workflows/engine-flatpak.yml` builds the engine Flatpak for aarch64 on GitHub's arm runner and publishes it through the pre-release `engine` and nexumia-de/phosh-apps to `flatpak.nexumia.de` ([hardening roadmap](hardening-roadmap.md), [development environment](dev-environment.md#app-flatpaks)).
* **Installer for app Flatpaks**: `--install-flatpak` turns an APK into its own Flatpak with the name, icon, URL schemes and permissions from the APK (`INTERNET` maps to network), without running any app code on the host; `flatpak/make-app.sh` is installed as `libexec/android-translation-layer/make-app-flatpak` for it and now grants audio playback by default ([installing apps](installing-apps.md#installing-an-apk-as-its-own-flatpak), [hardening roadmap](hardening-roadmap.md)).

## 2026-10-30
* **Vibration through feedbackd**: `Vibrator` calls feedbackd's Haptic D-Bus interface when it is there, so apps vibrate inside their Flatpak, where the input devices are hidden, and follow the feedback profile; the device file stays the fallback. Checked headless against feedbackd with a JNI harness and from inside an app sandbox ([hardening roadmap](hardening-roadmap.md), [fork workflow](fork-workflow.md)). The engine built in CI runs Chooser on the phone.
* **Installer service and signer check**: app stores in their own Flatpak install, uninstall, list and start apps through the new host service `de.nexumia.atl.Installer`, which only APKs requesting `REQUEST_INSTALL_PACKAGES` can reach and which asks the user on the host for every install and uninstall. Signers are now verified over the whole APK with AOSP's v2/v3 verifier; unsigned, changed and foreign-signed APKs are refused ([installing apps](installing-apps.md#app-stores-in-their-own-flatpak), [hardening roadmap](hardening-roadmap.md)).
* **Store installs end to end, links**: sandboxed F-Droid installed, opened and uninstalled Chooser through the installer service, asked on the host each time; apps without the install permission cannot reach the service. Generated apps are now D-Bus activatable, so a login redirect reaches the running app; `make-app-flatpak` no longer skips updates because of a crash in `flatpak info` ([installing apps](installing-apps.md#links-into-and-out-of-the-sandbox)).
* **Installer service interface versioned**: the interface is one XML file, the service reports `Version` (1), and ATL in the sandbox checks it before its first call with clear messages, since the host package and the engine are updated separately; it stays in this repository ([installing apps](installing-apps.md#interface-and-versions)).
* **Apps installed from a file get --sdk-int 26**: F-Droid opened from the owner's Downloads folder installed but did not start, since without `--sdk-int` ATL reported its minSdk 24; the install page and `--install-flatpak` now use 26 (or a higher minSdk), like app stores ([installing apps](installing-apps.md#opening-an-apk-file)).
* **DB Navigator login after the redirect**: on the owner's phone the login hung after the browser's redirect; ATL now calls `onPause`, `onNewIntent`, `onResume` for an open activity like Android ([app status](apps.md), [fork workflow](fork-workflow.md)).

## 2026-10-30
* **WebView by default**: ATL starts WebKit when an app loads the first page into a WebView, `ATL_UGLY_DISABLE_WEBVIEW` turns it off; wrap_content takes the height of the page, and `setJavaScriptEnabled` is honoured (Android's default is off). `setBlockNetworkLoads` is still ignored. DB Navigator's tickets and BahnCards need it. [Apps](apps.md)
* **Share dialog as a layer**: the Copy/Email dialog is an `AlertDialog` in the app window instead of a window of its own, which phoc showed over the accent colour.
* **Restart intents**: `Intent.makeRestartActivityTask` closes DB Navigator's cookie screen.
* **Text and buttons match Android**: `TextView` sizes are pixels (they were points, 1.33 times too big); gravity, hints, `maxLines`, `singleLine`, compound drawables from XML, `minWidth` and `minHeight` work; `Button`s honour text size and centre their label; `AlertDialog` has one row of buttons; a closed `Spinner` uses `getView` without GTK's arrow and frame. `spinnerStyle` is the default style of `Spinner`.
* **App fonts**: `Typeface` loads an app's fonts (assets, font resources, buffers) through fontconfig; files are kept in `_fonts_` of the data directory. `Paint` and `TextView` use the family. Variable axes and exact weights are not read: a Typeface has a family and bold/italic.
* **smallestScreenWidthDp**: set from the monitor, so `layout-sw350dp` and similar resources are chosen.
* **Post & DHL fonts and gradients**: AndroidX copies a font resource to a temporary file, loads it with `Typeface.createFromFile` and deletes it; fontconfig read the file only later, so text was boxes or the default font. `createFromFile` now keeps a copy in `_fonts_`. `LinearGradient` and `RadialGradient` were empty, so vector drawables with gradient fills were black; paths are now filled and stroked with GSK gradients in `GskCanvas.drawPath`. Other drawing calls still ignore shaders ([app status](apps.md)).
* **Post & DHL bottom navigation and text**: a view's background drawable is stretched to the view like on Android (GtkPicture kept its intrinsic aspect ratio, so the yellow navigation bar was a square in the middle). `StaticLayout` honours its alignment, so centred Compose text is centred. `TextView.setTextAppearance` applies colour, size, style and `fontFamily`, and `Resources.getFont` loads font files and font family XML; AppCompat's fast font path works with the API 28 `createFromFamiliesWithDefault`. Aurora Store and Chooser checked headless afterwards ([app status](apps.md)).
* **Aurora Store icons**: on the phone Aurora showed no app icons. Coil, its image loader, keeps its disk cache in `java.io.tmpdir`, which ATL left at `/tmp`, so `/tmp/coil3_disk_cache` belonged to whichever user ran Aurora first (here a headless test as `claude`) and other users could not write it. Like Android, ATL now sets `java.io.tmpdir` to the app's cache directory ([app status](apps.md)).
* **No app code while installing**: `--install` created the app's own `Application`, ran `onCreate` and its content providers and built its main activity, so the app's code ran inside the install. On the phone Duolingo's install from Aurora Store ran Duolingo code, ended without a launcher and Aurora stayed at "Installing" (not yet confirmed with the fix: the APK is still needed). `--install` now loads the APK with a plain `Application`, like `--install-ask` and `--install-flatpak` ([installing apps](installing-apps.md)).

## 2026-10-31
* **Duolingo**: installs from Aurora Store and no longer crashes at start, after `Context.bindService` with an Executor, `DisplayManager.getDisplays` returning the default display, `LayoutInflater` methods with a context, a few API 28-29 methods, and `Theme.setTo` between two AssetManagers: since contexts with another configuration get their own AssetManager, a theme copied from one lost the app's entries (Duolingo's splash theme, "You need to use a Theme.AppCompat theme"). It still stays on an empty splash screen ([app status](apps.md)).
* **Duolingo splash, part 1**: The splash hang was not the splash condition: all threads were idle, the app waited for events ATL never sent. Fixed on the way: the application's process name was null (WorkManager ignored all work), `ActivityLifecycleCallbacks` were never called (androidx's `ProcessLifecycleOwner` never reached the foreground), `FragmentManager.findFragmentByTag` always returned null (needed by `ProcessLifecycleOwner` below API 29; Aurora crashed without it), network callbacks got no initial `onAvailable`, and eight missing methods. Duolingo now runs its startup tasks and loads its remote configuration, but still shows the empty splash ([app status](apps.md)). Checked headless: Aurora, DB Navigator, Post & DHL and F-Droid look as before (F-Droid's extra right-hand pane is the same on the old build). [Development environment](dev-environment.md): the keyring daemon reads `XDG_DATA_HOME` of the test session, not of the app.
* **Duolingo welcome screen**: The splash hang was androidx's activity `Lifecycle`: from API 29 it is driven by `Activity.registerActivityLifecycleCallbacks` with pre and post events, a stub in ATL, so no activity of an app for API 29 and newer ever got STARTED. ATL now runs the lifecycle through `perform*` methods with these callbacks, accepts frame metrics listeners and has the API 29 `android.graphics.fonts` classes; Duolingo shows its welcome screen ([app status](apps.md)). [Development environment](dev-environment.md): ART method tracing shows which app methods ran. Aurora, DB Navigator, Post & DHL and F-Droid look as before.
* **Method for every app**: Apps now go through a fixed order instead of crash after crash: manifest, static list of missing and stubbed elements, stub log at run time, fixes, comparison with real Android, per-feature audit ([bringing up an app](app-bring-up.md), rule in `AGENTS.md`). `tools/atl-gaps.py` and `tools/atl-stublog-rewrite.py` moved into the repository, `tools/atl-stub-hits.py` is new. The gap tool no longer counts classes an app ships itself (`android.support`) and now lists references into empty ATL methods, also on screens no test reached. Generated snapshots in `app-audit/` record every element, so a commit's diff shows what closed.
* **First audit**: All seven apps audited per feature ([app audit](app-audit.md)). Found: password fields show the text, permission requests are never answered, Duolingo's GET STARTED crashes on `Vibrator.hasAmplitudeControl`, drawable states and view transforms are empty, Aurora closes after onboarding because ProcessPhoenix cannot restart a single process. Nothing was fixed in this change.
* **Duolingo sign-in screen**: A static list of framework references ATL lacks (classes, methods and fields, split by caller: the app's own code, obfuscated code, libraries) and a local stub log showed what the sign-in screen needed: `TypedValue.isColorType`, `View.setAutofillHints`, `WindowInsets.inset` and other methods Duolingo's own code calls. It now opens; a real sign-in is an owner test ([app status](apps.md)). Aurora, DB Navigator, Post & DHL and F-Droid are pixel-identical to before.
* **Most urgent audit findings**: Password fields are masked and tell the input method their purpose, `requestPermissions` answers with the current state instead of never, `MediaPlayer` and `SoundPool` got their missing controls and callbacks, and `Vibrator` got its capability queries. Duolingo's GET STARTED opens the coach screen. Sound and a real sign-in are owner tests ([app audit](app-audit.md)).
* **Duolingo sign-in reaches the server**: SIGN IN, FACEBOOK and GOOGLE aborted in the `AndroidComposeView` constructor. An app with minSdk 32 has no Compose SDK checks left, so ATL now has the API 29 `android.graphics.RenderNode` on top of `android.view.RenderNode`, `RecordingCanvas`, colours as `long` and the `View` methods Compose calls. SIGN IN then claimed there was no connection, because ATL's network lacked `NOT_SUSPENDED`. Random data now gets "Wrong username or password" from the server ([app status](apps.md)). `tools/atl-fill-text.c` fills text fields in headless tests ([development environment](dev-environment.md)).

## 2026-11-02
* **Google Play services**: Owner decision of 2026-11-01 recorded ([decision](decisions/gms-local-only.md), `AGENTS.md`): local GMS APIs run; Google's certificate and integrity/attestation responses owner-configurable (amended 2026-11-02/2026-11-28, see [decision](decisions/gms-local-only.md)). [GMS compatibility](gms-compat.md) lists the GMS, Firebase and Play APIs in DB Navigator, Post & DHL, Duolingo and WhatsApp (CoMaps, Gadgetbridge, Super Productivity, FluffyChat and Aurora Store ship none) and shows that the client libraries check Google's certificate before any GMS API, so a local GMS cannot be reached without it. Upstream's fake GMS with Google's certificate is now behind `ATL_GMS_STUB` (off): apps see a phone without GMS; the first screens of the three apps are unchanged. [Development environment](dev-environment.md): an ATL in its own prefix runs the Java code of libart's prefix unless started with `RUN_FROM_BUILDDIR`.
* **GMS amended**: The owner allows Google's certificate for ATL's local GMS, like microG; the responses are produced on the phone without Google's servers, and integrity/attestation are owner-configurable ([decision](decisions/gms-local-only.md), `AGENTS.md`). `ATL_GMS_STUB` is per app and kept by `--install`. [GMS compatibility](gms-compat.md) has the plan for fused location (microG's broker and location service ported into `gstub.jar`) and Maps.
* **Bluetooth and Gadgetbridge**: ATL had no Bluetooth. `android.bluetooth` now runs on BlueZ over the system bus: adapter, devices, bonding, classic discovery, LE scanning and the GATT client with notifications ([Bluetooth on BlueZ](bluetooth.md)). Gadgetbridge 0.95.1 starts, after `XmlBlock.nativeGetText` and a few smaller gaps, and its discovery finds the owner's Amazfit Balance headless. Connecting to the watch is an owner test ([app status](apps.md)). GATT server, RFCOMM and notification forwarding are missing ([app audit](app-audit.md#gadgetbridge)).
* **Gadgetbridge: install and notifications**: F-Droid marked Gadgetbridge incompatible because ATL's `getSystemAvailableFeatures` was empty while the app requires `android.hardware.bluetooth`. Installing the APK file said unsigned because the v3 signature verifier picked signers for the app's emulated API level (23) instead of the platform's; it now verifies as API 32. `NotificationListenerService` gets the desktop's notifications through a session bus monitor when `ATL_ENABLE_NOTIFICATION_LISTENER` is set ([Bluetooth on BlueZ](bluetooth.md), [app audit](app-audit.md#gadgetbridge)).
* **Gadgetbridge pairing hung**: An activity started from another one's `onCreate` was shown below it, and a page closed with back never reported to `onActivityResult`, so the pairing page waited forever. `finish()` now delivers the result (`RESULT_CANCELED` unless set), as on Android. BlueZ discovery that answered `InProgress` is now stopped. Pairing reaches the watch's authentication headless.
* **Gadgetbridge Bluetooth connection**: Reconnects failed with `le-connection-abort-by-local` because BlueZ aborts an LE connect while discovery runs; ATL now pauses discovery around Connect and Pair. ATL has its own BlueZ pairing agent (Android's `ACTION_PAIRING_REQUEST`, with a code dialog when the app does not answer), `createBond` reports its own result, and a receiver registered several times gets each broadcast once (Gadgetbridge had opened five parallel connections). Headless with the watch: pairing with the code dialog, one connection, sync of 11 rounds, and automatic reconnect after `bluetoothctl disconnect`. `ViewGroup.removeViews` was missing and crashed the device list on disconnect.
* **Gadgetbridge sync and charts**: After pairing, Gadgetbridge aborted on `ImageView.setImageLevel` (Drawable had no levels), every sync and Find device failed with `CloneNotSupportedException` (`Intent` not cloneable), the sync button's progress bar aborted because `AnimationUtils.loadInterpolator` returned null, and the HRV page aborted because androidx GridLayout needs `android.util.LogPrinter`. All four fixed (commits in [fork-workflow](fork-workflow.md)); tested with the owner's Amazfit Balance: pairing, sync and charts work.
* **Handoff rules**: parallel agents write findings after every step, commit WIP, use their own prefix and the build lock, and keep secrets out ([dev-environment](dev-environment.md#parallel-agents-and-handoff)); AGENTS.md only links there.
* **GitLab mirror**: `phosh` and `master` are pushed to the owner's GitLab fork on every push ([fork-workflow](fork-workflow.md#mirror-on-gitlab)); needs a deploy key set up by the owner.

## 2026-11-04: permission service security fixes

Review findings fixed: `de.nexumia.atl.Permissions` runs as its own
process (an app allowed to talk to it could reach the installer's
methods through the shared connection's unique name), and the installer
checks every caller's sandbox policy; callers are identified through the
broker's process fd; concurrent requests share one dialog and the
"not after the second no" count is re-read when storing; `AudioRecord`
checks per object. `flatpak/permissions-test.sh`: 16 checks, including
the unique-name call and two concurrent requests.

## 2026-11-03: runtime permissions through the installer service

`de.nexumia.atl.Permissions` asks with the desktop's access dialog and
stores answers in the permission store (table `de.nexumia.atl`); ATL's
`checkSelfPermission`, `requestPermissions` and `AudioRecord` use it in
an app's Flatpak, including `atl.google-services` (warning, default
denied). Headless with GTK's dialog: not requested → no, contacts
allowed, Google denied, microphone allowed and written into the
PipeWire rules. Not yet tried inside a real app Flatpak.
## 2026-11-04: microphone: separate pulse server instead of property rules

Security review: pulse clients can overwrite
`pipewire.access.portal.app_id`, so the 2026-11-03 rules were
bypassable (`PULSE_PROP=...`). Now apps without the microphone get only
the socket of a second pipewire-pulse that refuses all record streams;
matching every client with and without `application.name`. Headless:
denied app plays, cannot record microphone or monitor, also with forged
properties, and cannot reach the normal socket; allowed app records.
Native PipeWire with the WirePlumber rule was the alternative: its
`pipewire.*` keys come from the server, but ATL's ALSA default and
WebKit's GStreamer use pulse, so it would need changes in both.

## 2026-11-03: microphone blocked in PipeWire, headless

WirePlumber 0.5.18 `access.rules` + `access.permission-managers` and
pipewire-pulse `pulse.rules` (`block-record-stream`) on
`pipewire.access.portal.app_id`, in the user's own configuration:
a fake ATL Flatpak client (bwrap with `/.flatpak-info`) plays but cannot
record the microphone or a sink monitor; an allowed one can
(`flatpak/microphone/test.sh`). The WirePlumber rule alone left sink
monitors recordable through pipewire-pulse.

## 2026-11-03

* **Back navigation**: Besides the header bar button, a swipe from the left or right edge and the keys Escape, Alt+Left and XF86Back go back; they send `KEYCODE_BACK` like Android, so dialogs (`OnKeyListener`, cancelable) and `Activity.onKeyDown`/`onKeyUp` see it before `onBackPressed`. `ATL_NAVIGATION=buttons|gesture|both` picks the on-screen means ([back navigation](navigation.md), [decision](decisions/navigation.md)). `wl-pointer key` types keys headless.
* **HeliBoard**: [Feasibility](android-keyboard.md) of HeliBoard as the Phosh keyboard through ATL's existing IME host (size M; risks: lock screen, memory, start time). Its settings run headless; as on-screen keyboard its input view appears under headless phoc but is not usable yet ([app status](apps.md)).
* **GPSLogger and location**: `LocationManager` only handled one `requestLocationUpdates` variant, never stopped the portal session and its `Location` lacked most fields, so GPSLogger 138 aborted at its first fix. Registrations now follow Android (Looper, Executor, `PendingIntent`, `LocationRequest`, minimum time and distance, `removeUpdates` ends the portal session) and the fix time is right (the portal's second timestamp field is microseconds, not milliseconds). Headless with a fake location portal GPSLogger logs and uploads through its Dawarich sender ([app status](apps.md)).
* **HeliBoard types**: Under headless phoc HeliBoard now types into a GTK entry and takes over from Stevia when it stops; a reversible phone test is under Needs owner ([keyboard](android-keyboard.md), [app status](apps.md)).

## 2026-11-03: internet asked on the install page

`--install-ask --install-flatpak` asks "Allow internet?" for apps with
`INTERNET` (no default, Install disabled until answered); the answer is a
Flatpak user override, not metadata. Headless with GPSLogger: "No
internet" → override `shared=!network`, metadata without network;
uninstall removed the override.

## 2026-11-04: App info page

`--app-info <package>` shows an installed app Flatpak's version,
Internet, permission answers, More Permissions, Clear Data and
Uninstall. Headless (`flatpak/app-info-test.sh`, own Flatpak directory
and permission store): Internet and microphone switched on → override
`shared=network`, `sockets=pulseaudio`, store answer yes.

* **Push messages**: Scan of the apps: DB Navigator, Post & DHL and Duolingo use only FCM, WhatsApp FCM and its own connection, FluffyChat UnifiedPush. FCM cannot be routed to ntfy; Google's servers only per app with consent (`atl.google-services`, owner decision 2026-11-03). UnifiedPush maps to the host distributor over D-Bus ([push](push.md)).
* **UnifiedPush bridge and FCM without consent**: The connector found no distributor (null package name); ATL now reports any `org.unifiedpush.Distributor.*` on the session bus as `org.unifiedpush.distributor.dbus`, owns the app's name before registering, maps UNREGISTER, failures, message ids and Unregistered. c2dm registrations get `SERVICE_NOT_AVAILABLE` at once without `atl.google-services` ([push](push.md)).
* **UnifiedPush on D-Bus activation**: the connector is exported before the app owns its name and takes calls in a worker thread; calls wait until `Application.onCreate` has run, so the push that started an app reaches it (checked headless). Without `atl.google-services` no c2dm intent and no external Google Play services start leaves the app ([push](push.md)).
* **Wake windows**: the owner decided that Android apps never keep the phone awake; a system timer wakes it at a user-set interval and ATL apps run their due alarms in a short window ([decision](decisions/wake-windows.md)). Measured: the phone had not suspended in 2 days (a session inhibitor), unprivileged alarm timers get `EPERM`.
* **Push server setting**: KUnifiedPush, now on the phone, is configured on Phosh with `atl-push-server get|set|reset` (default KUnifiedPush's own, KDE's `https://unifiedpush.kde.org/`; no published usage terms), over its D-Bus Management interface when it runs, else in the per-user file. Tested headless with a local ntfy: ATL bridge to KUnifiedPush to ntfy and back. It costs about 50 MB PSS and no measurable CPU at idle ([push](push.md)).

## 2026-11-04: "Android apps" page

`--android-apps`: navigation, push server, wake interval (read-only),
signature checks, installer rights per store and the installed apps;
reached from App info. Headless (`flatpak/android-apps-test.sh`, fake
apps, stand-in `atl-push-server`): store switched off → override
`Installer=none`, push server set, navigation "gesture" saved and given
to every app.
## 2026-11-04: legacy permission review

Apps with target SDK or SDK_INT below 23 get one review dialog of their
dangerous permissions before their code runs (service method `Review`,
GTK/Phosh access dialog with check boxes, default off, shown once).
Headless (`flatpak/legacy-review-test.sh`, 7 checks): camera ticked →
yes, others no, internet not listed, second call without a dialog.
## 2026-11-04: App info from the launcher

Generated launchers get the action "App Info"; ATL in the sandbox
answers it without starting the app and calls the permission service's
new `OpenAppInfo` (interface version 2), which opens `--app-info` for
the caller on the host. Headless: the service part (`permissions-test.sh`,
24 checks); the in-sandbox part needs an engine build.

## 2026-11-04: updates without asking

App stores in their own Flatpak may update the apps they installed
without the install page, as on Android 12+, once **Update Apps Without
Asking** is on in the store's App info, and only for updates that ask
for nothing new ([installing apps](installing-apps.md#updates-without-asking)).
The installer of record is kept in each app Flatpak,
`setRequireUserAction` reaches the host, `getInstallerPackageName`
answers from the record (installer interface version 2), a notification
tells about each such update. The main program's option struct is
zeroed before parsing (a new field made `--install-flatpak` crash).
Headless (`flatpak/auto-update-test.sh`, 19 checks, all ok).
## 2026-11-04: F-Droid updates apps without asking

With **Update Apps Without Asking** on, the switch is the consent:
stores run at SDK 26, below the level where they ask for no user action
themselves ([installing apps](installing-apps.md#updates-without-asking)).
`PackageInfo.signatures` comes from the v3/v2 signing block too, so
F-Droid lists updates for apps signed with v2/v3 only; `JobScheduler`
waits for a job's network (Wi-Fi-only updates). End to end headless:
F-Droid in its own Flatpak updated Chooser 1.4.11 to 1.5.0 by its own
update job, without a page. Updates while the store is closed are not
done yet.
## 2026-11-04: atl-local gets appstream branches

`flatpak update --user` failed on the owner's phone: "No such ref
'appstream2/aarch64' in remote atl-local". `make-app-flatpak` exported
apps without appstream data; it now runs `flatpak build-update-repo`
after each export ([development environment](dev-environment.md#app-flatpaks)).
## 2026-11-04: Bluetooth asked on first use, not at install

The install page asked "Allow Bluetooth?" for every app with a Bluetooth
permission, F-Droid included, which uses it only to swap apps nearby. It
is now asked when an app first uses Bluetooth; "Allow" opens BlueZ in
the sandbox and restarts the app once ([installing apps](installing-apps.md)).
The permission service freed each request's key twice and crashed after
every answer (D-Bus started it again for the next question). Headless:
`flatpak/bluetooth-test.sh` (10 checks), `flatpak/permissions-test.sh`
(24 checks).

## 2026-11-04: HeliBoard colours (colour filters and tints)

On the phone in dark style HeliBoard's key area was a white surface
with white labels. HeliBoard colours its views after inflation with
`BlendModeColorFilter` (MODULATE) and multiplying tints; ATL dropped
nearly all of it. Colour filters of every kind now become a colour
matrix (Paint, a native filter paintable for bitmaps and nine-patches,
the filtered colour of a `ColorDrawable` background); `DrawableContainer`
passes filter, tint, state and level on; drawables from the resource
cache are separate objects; `ImageView` applies its colour filter and
image tint. A long press no longer aborts when it ends. Light and dark
tested headless with `--sdk-int` 26 and 30; F-Droid, Gadgetbridge and
Chooser compared with `phosh` ([app status](apps.md),
[keyboard](android-keyboard.md)).

## 2026-11-06: DB Navigator pages on the first tap, shadows

* **First tap on Compose screens**: on a newly shown Compose screen (Legal notice, Licences) the first tap did nothing. ATL sent hover events (from GTK crossings and the headless mouse) straight into a press, without Android's `ACTION_HOVER_EXIT`, and with raw = local coordinates and time 0. Hovering now ends before a press, there is no hover during a press or from touch screens, and hover events get window coordinates and a real time. Ruled out on the way: `isInTouchMode()` (still false) and hidden views in the touch hit test ([app status](apps.md)).
* **Gradient rectangles**: `GskCanvas.drawRect` and `drawRoundRect` ignored shaders, so DB Navigator's drop shadows were black bars; they now go through `drawPath` with GSK gradients ([app status](apps.md)).

## 2026-11-07: komoot

* **komoot**: komoot 2026.44.2 from Google Play (Aurora Store, Pixel 9a profile) starts and reaches sign-in headless. Missing APIs on its start path were filled in groups from the gap list, and `View.isShowingLayoutBounds()` returns `false` instead of `true`, which had covered Compose screens in red debug bounds. Bar colours come from the theme instead of a fixed red and grey ([app status](apps.md), [app audit](app-audit.md)).

## 2026-11-07: DB Navigator location

* **Fused location in gstub**: the fake GMS package answers `GoogleLocationManagerService.START` with a broker and a location service on ATL's `LocationManager` (location portal): `getLastLocation`, `updateLocationRequest`, location availability and `checkLocationSettings`. DB Navigator's Nearby lists the stops around a fake position at Berlin Hbf instead of waiting forever; without location it shows its normal hint. `WorkSource` is `Parcelable` now; the client's `LocationRequest` aborted on it ([app status](apps.md), [GMS compatibility](gms-compat.md)).
* **Merged with the komoot work**: `Activity.addContentView` came with both branches; the one from `phosh` stays. komoot's row notes that it needs `GMS_STUB_APPS` for location.

## 2026-11-08: Owner decisions

* **Sandbox accepted**: the owner confirmed the threat model and [one Flatpak per app](decisions/app-sandbox.md), which is now Accepted; phase 0 of the [hardening roadmap](hardening-roadmap.md) only lacks a WebView app and the start time.
* **Back navigation accepted**: default `ATL_NAVIGATION=both` ([decision](decisions/navigation.md)); per app or global later is still open.
* **Background location and boot autostart**: both per app, only for apps the owner allows; the boot autostart entry is not built yet ([hardening roadmap](hardening-roadmap.md)).
* **Phone**: speech-dispatcher, espeak-ng and flatpak-builder installed; the owner allows tests on the phone's own hardware within what `claude` reaches ([development environment](dev-environment.md)).
* **Base cost plan**: the owner dropped Gadgetbridge for its base cost, memory most likely; [performance.md](performance.md) sets the goal (lower what every ATL app costs, memory first, ideally better than Android), the measures and the order: measure, analyse with Fable, fix one cause at a time.
* **First merge request merged**: art_standalone!50 (wolfssljni, F-Droid crash) was merged by upstream on 2026-11-03 with its Claude Code note; [fork workflow](fork-workflow.md) records it.
* **Where upstream stands**: [fork workflow](fork-workflow.md) records the maintainers' AI stance (issue #32), their active work (microG, AccountManager, APK signatures in !351) and which of our candidates overlap or should not be sent (lambdas: upstream goes with d8).

## 2026-11-08: Code analysis of the base cost

* **Code analysis for issue #118**: [performance.md](performance.md) gets a "Code analysis" section, written from the code of ATL, art_standalone and bionic_translation while the baseline suite ran on the phone. Ranked causes of the 175 MB floor every ATL app pays: the boot image relocated privately in every process (`-Xnorelocate`, S, about 25 to 30 MB), WebKit linked into every app (lazy load, S-M), GL with LLVM and Vulkan both loaded (GTK initialises both, Alpine's Mesa links LLVM; S for the choice), the framework classes outside the boot image (M), frames on a 10 ms timer instead of the display (M, CPU), CheckJNI always on (S, CPU), bitmaps twice and a GPU renderer per draw (M), threads (small), the boot image built per user (S-M). Ruled out: apps are compiled with dex2oat `speed` at first start, there is no GC thread pool. Sharing: no zygote-style fork sharing is possible with per-app Flatpaks; only file-backed pages share, so the engine must carry the boot image and oat files unchanged and relocation must be off; the private per-app floor is estimated at 100 to 130 MB after the fixes. Nothing implemented; the measurements replace the estimates.

## 2026-11-08: Upstream sync with ContentProvider overlap

* **Upstream merge (pull request #116)**: upstream implemented `ContentProvider.call`, batch operations (`ContentProviderOperation`, `ContentProviderResult`, AOSP-based and parcelable), sync adapters on `requestSync`, `Drawable.isAutoMirrored` and `Bitmap.getGenerationId`, overlapping our `api-impl: ContentProvider: PipeDataWriter, call, batches and defaults` and the Drawable base methods. Upstream's versions were taken; our duplicates were dropped. Kept from the fork: `PipeDataWriter`/`openPipeHelper`, typed asset files, `bulkInsert`, `query` with a Bundle or `CancellationSignal`, lifecycle defaults, `ContentResolver.removePeriodicSync`, `ContentValues.isEmpty`. Back references, `withValue`, `withExpectedCount`, `withYieldAllowed`, `withExceptionAllowed`, `newAssertQuery` and the `is*` queries were ported onto upstream's `ContentProviderOperation` (back references are stored as values like AOSP does; such an operation cannot be parcelled yet). `getIsSyncable` now returns 1 (upstream) instead of 0. Checked with javac against the JDK only (no libcore here): no errors in the merged files; not built or tested on the phone.

## 2026-11-08: Baseline passes 1 and 2

* **Baseline for issue #118, incomplete**: [performance.md](performance.md) "Results" gets the tables of passes 1 and 2 (Chooser and Gadgetbridge 3 runs each; HeliBoard, DB Navigator and the pair once), the result files are in `docs/performance/suite-p1` and `suite-p2`. The unattended series stopped at 16:28 during pass 3, so passes 3, 4 and 5 are open; suspected cause (unverified): the `claude` user's processes end with its last SSH connection (`Linger=no`). Findings: Chooser uses about 9.8 s CPU and 3600 wake-ups per minute while covered (its main thread), the other apps 3 to 33 ms; PSS after start 200 to 300 MB; two apps share about 106 MB.

## 2026-11-08: Why the baseline series stopped

* **Long runs as user units**: the series stopped at 16:28 because logind on the phone has `KillUserProcesses=yes` and killed the SSH login's session scope (with the `nohup setsid` jobs in it) when the laptop's connection timed out at 16:31 (journal). The owner enabled linger for `claude`, which keeps the user manager but not the session scope; long runs now start with `systemd-run --user` ([development environment](dev-environment.md#agent-on-a-laptop-over-ssh), [performance](performance.md#results)).

## 2026-11-08: Boot image without relocation, CheckJNI opt-in

* **Runtime flags (#118)**: ATL starts ART with `-Xnorelocate` (opt-out `ATL_RELOCATE_BOOT_IMAGE=1`) and without CheckJNI (opt-in `ATL_CHECK_JNI=1`). Chooser's covered idle CPU fell from 8.3 to 6.6 s per minute and the first frame comes 4 to 9 % earlier; memory is unchanged within noise (boot image 1.9 MB less private dirty; the analysis' estimate of 25 to 30 MB was wrong, corrected in [performance](performance.md#1-the-boot-image-is-relocated-privately-in-every-process)). Rendering with GL only (`GDK_DISABLE=vulkan`) was measured and rejected: more GPU memory, later first frame, a crash in Mesa. `tools/app-smoke.sh` starts every app of [apps.md](apps.md) once ([performance](performance.md#fixes)).

## 2026-11-09: Evaluation of the measurements

* **Evaluation (#118, step 2)**: all runs of 2026-11-08 and 2026-11-09 read together, in the cloud. An ATL app really costs its PSS plus 62 to 100 MB of GPU memory that no smaps category shows (about 280 MB for Chooser and Gadgetbridge); of Chooser's 170 MB PSS only 71 MB is private dirty at start, the rest are file pages shared with other ATL apps or with Phosh. The largest unexplained blocks are GPU memory (a 62 MB floor even for apps that draw little) and `native-anon` (40 to 97 MB of ordinary heap, the app's class metadata among it, since ATL's dex2oat writes no app image). The fully covered background CPU is 3 to 10 ms per minute for all apps, so the idle problem does not exist. Ranked list of what can be implemented, with gains, confidence and sizes, in [performance](performance.md#evaluation-of-the-measurements-2026-11-09); the [handoff](performance/handoff.md) points to it. Needs owner: an Android reference for Gadgetbridge from Waydroid ([apps](apps.md#needs-owner)).

## 2026-11-09: MediaPlayer pipeline on first use, item 4 written up

* **MediaPlayer without a pipeline per sound (#118, item 11)**: `MediaPlayer` keeps only the path until the first `start()`, `seekTo()` or duration query, closes its GStreamer pipeline five seconds after playback ends and no longer plays every file through muted at start (upstream removed the same hack from `SoundPool`) or fakes `prepared` with duration 0. Expected: Chooser loses its 21 GStreamer threads and most of its extra Mesa threads and GL contexts, 12 to 15 MB. Implemented in the cloud, compiled against GTK 4 and JNI only; to build, measure and sound-test on the phone ([performance](performance.md#item-11-mediaplayer-pipeline-on-first-use-released-after-playback), [handoff](performance/handoff.md)).
* **Item 4 result in the doc**: the A/B of the framework on the boot class path (about 6 MB less private dirty memory per app, 10 MB of shareable image pages, first frame about 150 ms earlier) is now under Fixes in [performance](performance.md#item-4-framework-on-the-boot-class-path-ab-measured-not-merged), with what is still open on the phone.

## 2026-11-09: WebKit loaded with the first page

* **WebView glue in its own library (#118)**: `libtranslation_layer_webkit.so` holds the WebView glue and links WebKitGTK; `WebView.java` loads it before the first page or script, so apps without a WebView no longer map WebKit and its dependencies. Chooser and Gadgetbridge use 36 to 38 MB less memory (PSS and USS) each; CPU and GPU are unchanged. Post & DHL and DB Navigator still show their WebView pages ([performance](performance.md#item-2-webkit-loaded-with-the-first-page)).

## 2026-11-09: Covered runs, frame clock and bitmap renderer

* **Covered runs fixed (#118)**: `tools/perf-run.sh -c` covered the app with a maximized foot that left a strip of the app visible, so apps that redraw themselves went on drawing; foot now runs fullscreen. Fully covered, Chooser uses about 10 ms CPU per 2 minutes instead of 6 to 8 s per minute: the background CPU found so far was the cost of a visible window ([performance](performance.md#the-covered-runs-were-not-covered)).
* **Frame clock and bitmap renderer measured, not merged**: driving the Choreographer from GTK's frame clock (item 5) changed neither wake-ups nor CPU, since GTK already stops drawing a hidden window; one kept off-screen renderer for bitmaps (item 7) gave no clear gain. Both branches are kept ([performance](performance.md#items-5-and-7-measured-not-merged)).
* **Measured data in the repository (#118)**: the runs of 2026-11-08 and 2026-11-09 (`fix-*`, the item 4 A/B `ab-boot`, the full-cover check), the phone-side scripts and the agent's log are in `docs/performance/`, so the evaluation can go on without the phone; [handoff](performance/handoff.md) lists them, the item 4 result (about 6 MB less private memory per app, first frame about 150 ms earlier) and what is open.
