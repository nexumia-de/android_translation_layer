---
type: Concept
title: Domain filter (server log and tracker blocking)
description: How ATL logs which servers an Android app contacts and blocks trackers and the owner's servers, for one app or all apps - rules and their order, the hooks in the app's process and WebView, the block list, App info's Servers page, limits and tests.
tags: [privacy, trackers, dns, network, app-info, webview, flatpak]
resource: ../src/main-executable/domain_hooks.c
generated: { by: claude-code, at: 2026-12-31T04:00:00Z }
sources:
  - id: issue
    resource: https://github.com/nexumia-de/android_translation_layer/issues/254
    title: "Issue #254: design and owner's request"
  - id: hagezi
    resource: https://gitlab.com/hagezi/mirror
    title: HaGeZi DNS blocklists (Multi LIGHT, GPL-3.0)
---

# What it does

For every app that runs as its own Flatpak: a log of the servers it
contacts (names and IP addresses with the time first seen, never
content), known trackers blocked by default, and rules to block or allow
a server for one app or for all apps. The log stays on the phone. Threat
model: tracking and analytics SDKs
([hardening roadmap](hardening-roadmap.md)). It is not a firewall against
a hostile app (see [Limits](#limits)).

# Rules

Three levels; the first one that says something about the name decides:

1. this app's rules (`ATL_DOMAIN_RULES`, App info);
2. the rules for all apps (`ATL_DOMAIN_RULES_ALL`, "Android apps" page);
3. the block list (only names; off with `!list` in either rules).

Within a level the longest matching name wins: `+o1.ingest.sentry.io`
beats `-sentry.io`. Syntax: comma-separated `-name` (block), `+name`
(allow), `!list` (tracker list off). A name includes its subdomains, an
IP address matches only itself, however it is written (`::ffff:192.0.2.1`
is `192.0.2.1`).

The rules are variables of Flatpak user overrides, which the app cannot
change:

```sh
flatpak override --user --env=ATL_DOMAIN_RULES=-example.com de.nexumia.atl.<package>
flatpak override --user --env=ATL_DOMAIN_RULES_ALL=-example.com   # all apps
```

They are read when the app starts. `ATL_DOMAIN_FILTER=off` (per app or
global) turns log and blocking off. Without the list, the log or the
rules the app runs unfiltered: the filter never makes an app fail on its
own errors.

# Where the app is checked

| Traffic | Hook |
|---|---|
| Java (`InetAddress`, sockets, OkHttp, `HttpURLConnection`) | the main executable exports `getaddrinfo`, `gethostbyname*` and `connect`; it is linked with `-rdynamic`, so libjavacore calls these |
| the app's native code | the same symbols: bionic_translation resolves the app's imports with `dlsym(RTLD_DEFAULT)` |
| WebView | ATL's WebKit web process extension checks `send-request` and tells the app's process each new host (WebKit's network process resolves names itself) |

A blocked name answers "no such host" (`UnknownHostException`), a
blocked IP address refuses the connection (`ECONNREFUSED`), a blocked
WebView request is cancelled. IP addresses are blocked only by a rule
that names them, never by the list (CDNs share addresses). The app's
output has one line per blocked server:

```
ATL domain filter: blocked app-measurement.com (tracker list)
```

# Log

`~/.var/app/<id>/config/atl/domains`, one line `name<TAB>unix time` per
server, written once. Fixed IP addresses (no lookup before) are logged
as the address; connections to an address that came from a lookup count
under the name; loopback is not logged. A log over 256 KiB is moved to
`domains.1` at the next start, and writing stops at 1 MiB. App info
reads only regular files up to 2 MiB, since the app writes them.

# Block list

HaGeZi Multi LIGHT (GPL-3.0), wildcard "onlydomains" format, about
102 000 names, kept in `flatpak/blocked-domains/` (HaGeZi's GitHub account
has disappeared more than once, and the mirrors keep no old versions), a
module of `flatpak/de.nexumia.atl.BaseApp.yml`, installed sorted as
`/app/share/atl/blocked-domains` with its version and licence, and
searched in place (mmap, binary search). `flatpak/update-blocked-domains.sh`
fetches the newest one from HaGeZi's mirrors; the new list reaches the apps with the next engine. It
blocks e.g. `app-measurement.com`, `api.amplitude.com` and
`api.mixpanel.com`; not Crashlytics or Sentry. Missing tracker domains
are best reported to HaGeZi, which helps everyone.

# App info: Servers page

Row "Servers", "N contacted, M blocked", for apps with internet access
or the permission. The page
([screenshot](screenshots/servers-page-harness-2026-12-31.png), fake
data, desktop) has:

- "Block Known Trackers" (the list for this app);
- "Suggestions" when the engine has a file for the package, applied only
  on "Apply";
- servers grouped by base domain (public suffix list through libpsl;
  built without it, the last two labels), newest first. A group's switch
  is a rule for the base domain, a server's switch an exception. Each row
  says why ("Tracker list", "Blocked by you", "Blocked for all apps",
  "Allowed", ...) and "New" since the last visit;
- per row a menu with "Block for All Apps";
- "Fixed Addresses";
- "Copy Rules", "Paste Rules" (only rules are shared, never the log);
- "App Not Working? Allow All and Restart": the list off and this app's
  block rules removed, after asking; a running app restarts. Rules for
  all apps stay.

Other changes apply at the app's next start (restart banner). The
"Android apps" page has the global off switch, the tracker list for all
apps and the rules for all apps (add, remove).

App info runs on the host, so these pages come with the host package,
the filter with the engine Flatpak.

# Sharing

- Suggestions per app for all ATL users: `res/domain-rules/<package>`
  (format in `res/domain-rules/README`), installed to the engine's
  `share/atl/domain-rules/`. There is none yet: a suggestion is added
  only after it was checked with the app.
- User to user: Copy and Paste Rules, one line such as
  `-sentry.io,+api.dhl.de`.

# Limits

The filter is **best effort against ordinary tracker SDKs, not a
security boundary**. It runs inside the app's process, so code that wants
to get around it can. Neither logged nor blocked:

- native code with its own system calls, `android_getaddrinfofornet`, and
  UDP without `connect` (`sendto`, QUIC);
- a WebView's WebSocket connections and the requests of its service
  workers, which do not pass `send-request`. Seen with ATL's extension in
  WebKitGTK 2.52.6 on a desktop (2026-12-31): both reached a local
  server, the extension reported neither host. `sendBeacon`, `<a ping>`
  and dedicated workers did pass it. Closing this needs another mechanism
  (WebKit content filters);
- a WebView's `preconnect` and `dns-prefetch`: not tested whether they
  pass `send-request`.

Further gaps:

- apps that resolve names themselves (DNS over HTTPS, own resolver) are
  not filtered by name and show up only as IP addresses;
- only the queried name is checked, not what a CNAME points to: a tracker
  behind a first-party name that is an alias of a listed one passes;
- the log is written by the app's process, so a hostile app can change or
  avoid it. It cannot change the rules;
- runs outside a per-app Flatpak keep no log.

# With a DNS blocker

A device-wide DNS blocker can be used alongside. Then two places block,
and a server missing for an app may be blocked by either; the app's
output names only ATL's (`ATL domain filter: blocked`). To leave the
tracker list to the DNS blocker, switch "Block Known Trackers" off per
app or for all apps; rules and log stay.

# Tests

- `meson test domain-filter`: list search, rule order, normalisation,
  and the hooks in child processes (blocking, IP refusal, IPv4-mapped,
  logged once, rotation, off switch, fail open).
- `flatpak/domain-filter-test.sh SMOKE_APK`: with the installed engine
  and the smoke app (`-e mode=domains`), headless, without network: Java
  lookups and sockets and a WebView request are refused and logged, and
  nothing is with the filter off. CI runs it in the job `App smoke test`.
- Not covered automatically: native code of an app, App info's pages;
  see [owner checks](owner-checks.md).
