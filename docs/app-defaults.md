---
type: Concept
title: Default settings per app (app-defaults.txt)
description: The one data file that lists the settings single apps need to work in ATL, applied when the variable is not set - format, which variables are allowed, where it is installed, and why per-app differences live there and not in the code.
resource: ../res/app-defaults.txt
tags: [configuration, apps, compatibility, gms]
generated: { by: claude-code/2.1.312, at: 2026-12-06T18:30:00Z }
sources:
  - id: touchhle-options
    resource: https://github.com/touchHLE/touchHLE/blob/trunk/touchHLE_default_options.txt
    title: touchHLE, touchHLE_default_options.txt (recommended options per app, one line each, with guidelines)
  - id: darling-agents
    resource: https://github.com/darlinghq/darling/blob/master/AGENTS.md
    title: Darling, AGENTS.md (no bundle-ID checks or app-specific logic in the implementation)
---

# What it is

`res/app-defaults.txt` has one line per app that needs a setting to work:

```
# Shows Google's "won't run without Google Play services" error (2026-11-03)
de.hafas.android.db: ATL_GMS_STUB=1
```

The package name, a colon, then `NAME=value` pairs; text after `#` is a
comment. `android.atl.AppDefaults` reads it for the app that runs. A
variable set in the environment (`flatpak override --env=…`,
[environment variables](environment-variables.md)) always wins, also to
turn a default off (`ATL_GMS_STUB=0`).

touchHLE ships the same kind of file,[^touchhle-options] and Darling
forbids app names in its implementation altogether.[^darling-agents]
Before, the list was a Java array in `ATLToggles` (`GMS_STUB_APPS`).

# Rules

- Framework code never asks which app runs. What one app needs differently
  is a general setting plus a line here.
- Only settings an app cannot work without, each with a comment above it:
  what fails without it, and since when.
- Allowed variables are those in `AppDefaults.ALLOWED`, today
  `ATL_GMS_STUB` and `ATL_TEXTURE_VIEW_MAX_PIXELS`. A variable that sends data to someone
  (`ATL_GOOGLE_SERVICES`) or disguises the environment is never a default:
  those stay the owner's choice per app
  ([decision](decisions/gms-local-only.md)).
- A line that is not understood makes the whole file void, with a message
  on stderr; apps then run without defaults.

The build copies the file next to `api-impl.jar` (installed and in the
build directory). `meson test -C builddir app-defaults` checks the reader
and the file on a plain JVM.

Not in the file: `--sdk-int`, window size and other arguments of the
launcher, which the installer writes into each app's launcher
([installing apps](installing-apps.md)).
