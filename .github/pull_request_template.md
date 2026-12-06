<!-- One fix per pull request: name the app, the exact problem and the evidence. -->

## App and problem

<!-- App, version, what failed (crash line, wrong screen, hang) and how to see it. -->

## Cause and change

<!-- What ATL did wrong and what this changes. -->

## Evidence

<!-- Log excerpt or screenshots before and after; the stubs involved (ATL_STUB_LOG=1). -->

## Checks

- [ ] ATL builds; `meson test -C builddir` passes
- [ ] The apps of `docs/apps.md` start as before (`tools/app-smoke.sh -c OLD_DIR`), or a reason why this cannot affect them
- [ ] `docs/apps.md` and `docs/log.md` updated

Closes #
