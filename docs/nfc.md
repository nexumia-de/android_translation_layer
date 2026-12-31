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
  - id: pcsc-part3-sup2
    resource: https://pcscworkgroup.com/Download/Specifications/pcsc3_v2.01.09_sup2.pdf
    title: PC/SC part 3, supplemental document 2 (ATR of storage cards, transparent exchange FF C2)
  - id: nfcforum-t2t
    resource: https://nfc-forum.org/build/specifications
    title: NFC Forum, Type 2 Tag specification (capability container, TLV blocks, READ)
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
| `Tag.getTechList` | an ISO-DEP card: `IsoDep`, `NfcA` (A or B cannot be told from the ATR). A Type 2 tag: `NfcA`, `MifareUltralight`, and `Ndef` when it has a capability container |
| `Tag.getId` | PC/SC `GET DATA` (`FF CA 00 00 00`) if the reader answers it, else a random NFC-A UID (`08 …`) |
| `IsoDep.transceive` | `SCardTransmit`; card gone → `TagLostException` |
| `IsoDep.isExtendedLengthApduSupported` / `getMaxTransceiveLength` | `true` / 65279 |
| `IsoDep.getHistoricalBytes` | historical bytes of the PC/SC part 3 ATR |
| `NfcA.getAtqa` / `getSak` | `04 00` / `0x20` for an ISO-DEP card, `44 00` / `0x00` for a Type 2 tag (the usual ones; PC/SC hides the real ones) |

# Type 2 tags (MIFARE Ultralight, NTAG)

Stickers and cards that carry an NDEF message are mostly NFC Forum Type 2
tags. They speak no APDUs; a PC/SC reader shows one as a storage card and
passes raw frames with its transparent exchange.[^pcsc-part3-sup2]

| Android | ATL |
|---|---|
| discovery | a card whose ATR is `3B 8F 80 01 80 4F 0C A0 00 00 03 06 03 <name> …` (ISO 14443 A part 3) and whose name is not MIFARE Classic (`00 01`, `00 02`, `00 26`) |
| `NfcA.transceive`, `MifareUltralight.transceive` | `FF C2 00 01 Lc 95 n <frame> 00` after one "start session" (`FF C2 00 00 02 81 00 00`); the answer is data object `97`. An error status (`C0`), no answer or a NAK is an `IOException`. At most 253 bytes |
| `MifareUltralight.readPages` / `writePage` | READ (`30`) / WRITE (`A2`) as raw frames; `getType` from the ATR's card name (`00 3A` Ultralight C) and the UID's manufacturer byte |
| `Ndef` | The message is read at discovery, as Android does: capability container (page 3), then the TLV blocks from page 4 until the NDEF TLV (`android.nfc.Type2Tag`).[^nfcforum-t2t] `getCachedNdefMessage`, `getNdefMessage` (reads again), `getType` (`org.nfcforum.ndef.type2`), `getMaxSize` |
| presence | A reader notices that a storage card has left only when it talks to it, so a tag that was idle for 500 ms gets a READ of page 0 |
| `NdefMessage`, `NdefRecord` | as in AOSP (parsing with chunks, building, `createUri`/`createMime`/`createExternal`/`createTextRecord`) |

Read only: `Ndef.isWritable` and `canMakeReadOnly` are `false` and
`writeNdefMessage` throws, whatever the tag allows. A wrong write could
damage a tag for good, and there was no tag to try it on. `writePage` does
write: it is the app's own frame.

The reader must do its part: show the storage card ATR, answer `FF CA`
(UID) and carry the transparent exchange. USB readers for NFC tags do.
ifdnlnfc as released polls only for ISO-DEP cards; the fork
[nexumia-de/ifdnlnfc](https://github.com/nexumia-de/ifdnlnfc) (branch
`phosh`) adds Type 2 tags.

`libpcsclite` is loaded with `dlopen`, so ATL builds and runs without it. The
engine Flatpak ships it (module `pcsc-lite`, client library only), and
`make-app.sh` maps `android.permission.NFC` to `--socket=pcsc`.

# Not implemented

Raw frames to an ISO-DEP card (`NfcA.transceive` throws `IOException`), NFC-B
raw frames, NFC-F, NFC-V, NFC barcode and MIFARE Classic (the classes exist,
`get()` returns `null`), writing NDEF and formatting (`NdefFormatable`), NDEF on
Type 4 tags (ISO-DEP), host card emulation,
`ACTION_*_DISCOVERED` to apps that are not in the foreground, reader presence
check delay, adapter state broadcasts.

# Testing

Without hardware, the conformance tests cover `IntentFilter.addDataType`
(Qt's NFC module needs it) and NDEF messages (`NdefTest`);
`meson test -C builddir nfc-type2` reads tag memory images with `Type2Tag`
on a plain JVM. The path from reader mode to an app was tried with a stand-in
for `libpcsclite` that plays a reader with an NTAG215 (2026-12-27, not in the
repository): discovery, NDEF, a raw frame from the app, removal and a second
tag. With a real tag: the owner scanned an NTAG card in Creature Journal on a
Fairphone 6 with the patched ifdnlnfc (2026-12-28, owner's report; no log
kept). With a reader: `pcsc_scan -r` on the host lists it;
AusweisApp's "Check device and ID card" needs no PIN and checks detection,
extended length and card access (2026-12-07 on a Fairphone 6 with the kernel
NFC chip through ifdnlnfc: all checks passed).
