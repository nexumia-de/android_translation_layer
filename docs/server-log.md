---
type: Concept
title: Server log (which servers an app contacts)
description: The per-app log of server names an Android app looks up and fixed IP addresses it connects to - what is recorded and where, the hooks in the app's process and WebView, App info's read-only Servers page, why nothing is blocked, limits and tests.
tags: [privacy, trackers, dns, network, app-info, webview, flatpak, diagnostic]
resource: ../src/main-executable/server_log_hooks.c
generated: { by: claude-code, at: 2026-12-31T09:00:00Z }
sources:
  - id: issue
    resource: https://github.com/nexumia-de/android_translation_layer/issues/254
    title: "Issue #254: design and the owner's decision of 2026-12-31"
---

# What it is

For every app that runs as its own Flatpak: a list of the servers it
contacts, names and IP addresses with the time first seen, never content.
The log stays on the phone. It answers what a device-wide DNS blocker
cannot: **which app** asked for a name. It is a diagnostic, not a
security feature, and it is incomplete (see [Limits](#limits)).

# Nothing is blocked

The engine only records; every lookup and connection goes on as without
the log. Blocking is left to a device-wide DNS blocker on purpose: a
filter inside the app's process is no trust boundary (it runs with the
code it would restrict and has bypasses), it would be a second policy
beside the blocker's, and it would cover only ATL apps. Per-app blocking,
if wanted later, belongs at system level, outside the app's process (the
app's identity from its Flatpak cgroup, enforcement in the firewall), not
in the engine. Whether that is feasible is unchecked.

# What is recorded

`~/.var/app/<id>/config/atl/servers`, one line `name<TAB>unix time` per
server, written once:

- every server name the app looks up, lower case without a trailing dot
  (not: names without a dot, `.local`, `.localhost`);
- every connection to an IP address that did not come from a lookup, as
  the address (IPv4-mapped IPv6 as IPv4; not loopback). Connections to a
  looked-up address count under the name;
- the hosts of a WebView page's requests.

A log over 256 KiB is moved to `servers.1` at the next start, and writing
stops at 1 MiB. App info reads only regular files up to 2 MiB, since the
app writes them. Without the log or memory the app runs unlogged.

"Server Log" on the "Android apps" page turns it off for all apps
(`ATL_SERVER_LOG=off` in the global Flatpak user override). It applies
when an app starts.

# Where it is recorded

| Traffic | Hook |
|---|---|
| Java (`InetAddress`, sockets, OkHttp, `HttpURLConnection`) | the main executable exports `getaddrinfo`, `gethostbyname*` and `connect`; it is linked with `-rdynamic`, so libjavacore calls these |
| the app's native code | the same symbols: bionic_translation resolves the app's imports with `dlsym(RTLD_DEFAULT)` |
| WebView | ATL's WebKit web process extension sends each new host of `send-request` to the app's process (WebKit's network process resolves names itself) |

# App info: Servers page

Row "Servers", "N contacted", for apps with internet access or the
permission. The page
([screenshot](screenshots/servers-page-harness-2026-12-31.png), fake
data, desktop) is read-only: servers grouped by base domain (public
suffix list through libpsl; built without it, the last two labels),
newest first, "New" for what came since the last visit, and "Fixed
Addresses". App info runs on the host, so the page comes with the host
package, the log with the engine Flatpak.

# Limits

The log shows what passes the hooks, so **a server missing from it may
still have been contacted**:

- apps that resolve names themselves (DNS over HTTPS, own resolver) show
  up only as IP addresses;
- native code with its own system calls, `android_getaddrinfofornet`, and
  UDP without `connect` (`sendto`, QUIC) are not seen;
- a WebView's WebSocket connections and the requests of its service
  workers do not pass `send-request`. Seen with ATL's extension in
  WebKitGTK 2.52.6 on a desktop (2026-12-31): both reached a local
  server, the extension reported neither host. `sendBeacon`, `<a ping>`
  and dedicated workers did pass it;
- a WebView's `preconnect` and `dns-prefetch` were not tested;
- only the queried name is recorded, not what a CNAME points to;
- the log is written by the app's process, so a hostile app can change or
  avoid it;
- runs outside a per-app Flatpak keep no log.

# Tests

- `meson test server-log` (run by the engine build in CI): names, the
  hooks in child processes (lookups reach libc unchanged, no connection
  refused, logged once, IPv4-mapped and WebView forms, rotation, off,
  unwritable log).
- `flatpak/server-log-test.sh SMOKE_APK`: with the installed engine and
  the smoke app (`-e mode=servers`), headless, without network: Java
  lookups and sockets and a WebView page are logged, answers are the same
  with the log off, and there is no log then. CI runs it in the job
  `App smoke test`.
- Not covered automatically: native code of an app, App info's page; see
  [owner checks](owner-checks.md).
