---
type: Concept
title: Stub log (ATL_STUB_LOG)
description: Every framework method of api-impl that is empty or only returns a default value reports its first call and its number of calls when ATL_STUB_LOG is set - how it is built in, the log format, the tools that read it and what it costs.
resource: ../tools/stub_log_gen/src/StubLogInstrumenter.java
tags: [stubs, debugging, testing, compatibility, build]
generated: { by: claude-code/2.1.312, at: 2026-12-06T16:00:00Z }
sources:
  - id: kyty-linker
    resource: https://github.com/KytyPS5/KytyPS5/blob/main/src/loader/runtimeLinker.cpp
    title: KytyPS5, runtimeLinker.cpp (unresolved imports go to a thunk that logs the symbol and counts the call)
  - id: kyty-counters
    resource: https://github.com/KytyPS5/KytyPS5/blob/main/src/common/debugCounters.h
    title: KytyPS5, debugCounters.h (UnresolvedImportCalls among the counters of the performance overlay)
---

# What it is

An app that reaches a stub of ATL gets no error: the method returns
nothing, and the app waits for a callback or draws an empty screen. The
stub log names those methods. It is in every build of this fork and is
turned on per run:

```sh
ATL_STUB_LOG=1 android-translation-layer ... app.apk 2>app.log
```

KytyPS5, a PlayStation 5 translation layer, works the same way: an import
it does not implement goes to a thunk that logs the symbol and counts the
call, in every build.[^kyty-linker][^kyty-counters] Before, ATL needed a
rewritten source tree and an extra build for this
(`tools/atl-stublog-rewrite.py`, removed).

# The log

The first call of each stub prints the method, the thread and six stack
frames to stderr; the first frame is the stub itself:

```
ATL-STUB android.app.Application.registerActivityLifecycleCallbacks [main]
    at android.app.Application.registerActivityLifecycleCallbacks(Application.java:60)
    at com.example.App.onCreate(App.java:31)
    ...
```

Every ten seconds and at exit, each stub called since the last time
follows with its number of calls so far, most called first, as
`ATL-STUB-COUNT <calls><tab><method>`; the last line of a stub is its
total. An app that is killed loses at most the last ten seconds.

| Tool | Use |
|---|---|
| `tools/atl-stub-hits.py app.log` | One line per stub: method, calls (`?` if the run ended before the first count), first frame outside the framework (`-`: ATL called it itself) |
| `tools/atl-stub-hits.py --names app.log` | Method names only, to compare two runs with `diff` |
| `tools/app-smoke.sh` | Runs every app with the stub log, writes `<app>.stubs` and the number of stubs per app; `-c OLD_DIR` lists the stubs an app reaches now but did not in the earlier run |

How to read the log when bringing up an app is in
[bringing up an app](app-bring-up.md#3-stub-log).

# What counts as a stub

A method whose whole body is empty or returns `null`, `false`, `0`, `-1`,
`""`, an empty array, `Collections.empty…()` or a new `ArrayList`. Left
out: abstract and native methods, constructors, compiler-made methods, and
empty `void on…()` methods, which are hooks for subclasses and empty on
Android too. A stub on the log is therefore not always a bug: getters that
return `false` on purpose are listed as well.

# How it is built

`tools/stub_log_gen` reads the compiled classes of `hax.jar` with ASM (the
library `jni_upcall_gen` already needs) and puts
`android.atl.StubLog.hit("Class.method")` at the start of each stub;
`api-impl.jar` is made from the result. The sources are not touched.
`-Dstub_log=false` builds `api-impl.jar` without it.

`StubLog.hit` reads `ATL_STUB_LOG` once; without it a call is one static
call and one test of a constant field.

# Tests

`tools/stub_log_gen/test/run.sh` instruments a class with one method per
case, runs it on a plain JVM with and without the variable and compares
the stubs and counts. It runs as `meson test -C builddir stub-log`, and in
CI with the engine Flatpak (`run-tests` of the module in
`flatpak/de.nexumia.atl.BaseApp.yml`).
