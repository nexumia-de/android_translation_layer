---
type: Concept
title: NFC on PC/SC
description: How ATL maps android.nfc (NfcAdapter reader mode and foreground dispatch, Tag, IsoDep, NfcA, NfcB) onto PC/SC through the host's pcscd, what a phone's kernel NFC chip needs to appear there, what is left out, and how to test it.
tags: [nfc, pcsc, pcscd, isodep, eid, ausweisapp]
resource: ../src/api-impl/android/nfc/NfcAdapter.java
generated: { by: claude-code, at: 2026-12-07T16:45:00Z }
sources:
  - id: android-nfc
    resource: https://developer.android.com/reference/android/nfc/NfcAdapter
    title: Android developers, NfcAdapter (enableReaderMode, enableForegroundDispatch)
  - id: android-isodep
    resource: https://developer.android.com/reference/android/nfc/tech/IsoDep
    title: Android developers, IsoDep
  - id: pcsc-part3
    resource: https://pcscworkgroup.com/Download/Specifications/pcsc3_v2.01.09.pdf
    title: PC/SC part 3, ATR of contactless cards (3B 8n 80 01 ...) and GET DATA (FF CA)
  - id: flatpak-pcsc
    resource: https://docs.flatpak.org/en/latest/sandbox-permissions.html
    title: Flatpak sandbox permissions (--socket=pcsc)
  - id: ifdnlnfc
    resource: https://github.com/jurajsarinay/ifdnlnfc
    title: ifdnlnfc, a pcscd driver for Linux kernel NFC devices
---

# Why PC/SC

On Linux, contactless (and contact) smart cards are reached through PC/SC:
`pcscd` owns the readers and apps use `libpcsclite`. USB readers work through
CCID; a phone's built-in chip that the kernel drives (`/sys/class/nfc/nfc0`)
becomes a PC/SC reader with an IFD handler such as
[ifdnlnfc](https://github.com/jurajsarinay/ifdnlnfc), which needs
`CAP_NET_ADMIN` in pcscd. Flatpak passes pcscd's socket with `--socket=pcsc`,
so the app needs no privilege of its own. neard, the other user of kernel NFC,
has no API for raw APDUs.

# Mapping

| Android | ATL |
|---|---|
| `NfcAdapter.getDefaultAdapter` | an adapter when `libpcsclite` loads and pcscd answers, otherwise `null` (like a phone without NFC); `FEATURE_NFC` the same |
| `isEnabled` | pcscd has at least one reader |
| `enableReaderMode` / `enableForegroundDispatch` | a thread `NfcDiscovery` polls the readers every 250 ms; a newly present card is connected (shared) and handed over as a `Tag`: to `ReaderCallback.onTagDiscovered` on its own thread, or as `ACTION_TECH_DISCOVERED`/`ACTION_TAG_DISCOVERED` with `EXTRA_TAG`/`EXTRA_ID` to the activity's `onNewIntent` |
| `disable*` | the thread ends, the cards are disconnected and the PC/SC context released, so pcscd (`--auto-exit`) can switch the field off |
| `Tag.getTechList` | `IsoDep`, `NfcA`: PC/SC only hands out ISO-DEP cards, and A or B cannot be told from the ATR |
| `Tag.getId` | PC/SC `GET DATA` (`FF CA 00 00 00`) if the reader answers it, else a random NFC-A UID (`08 …`) |
| `IsoDep.transceive` | `SCardTransmit`; card gone → `TagLostException` |
| `IsoDep.isExtendedLengthApduSupported` / `getMaxTransceiveLength` | `true` / 65279 |
| `IsoDep.getHistoricalBytes` | historical bytes of the PC/SC part 3 ATR |
| `NfcA.getAtqa` / `getSak` | `04 00` / `0x20` (an ISO-DEP card; PC/SC hides the real ones) |

`libpcsclite` is loaded with `dlopen`, so ATL builds and runs without it. The
engine Flatpak ships it (module `pcsc-lite`, client library only), and
`make-app.sh` maps `android.permission.NFC` to `--socket=pcsc`.

# Not implemented

Raw NFC-A/B/F/V frames (`NfcA.transceive` throws `IOException`), MIFARE
Classic/Ultralight, NDEF (`Ndef`, `NdefFormatable`), host card emulation,
`ACTION_*_DISCOVERED` to apps that are not in the foreground, reader presence
check delay, adapter state broadcasts.

# Testing

Without hardware, the conformance tests cover `IntentFilter.addDataType`
(Qt's NFC module needs it). With a reader: `pcsc_scan -r` on the host lists it;
AusweisApp's "Check device and ID card" needs no PIN and checks detection,
extended length and card access (2026-12-07 on a Fairphone 6 with the kernel
NFC chip through ifdnlnfc: all checks passed).
