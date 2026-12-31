package android.nfc;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.util.Slog;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * NFC reader mode and foreground dispatch on PC/SC (pcscd); see PcscBackend.
 *
 * There is an adapter when pcscd answers (in a Flatpak: --socket=pcsc), and it is enabled when
 * pcscd has a reader. While an activity has reader mode or foreground dispatch on, a thread
 * watches the readers and hands every newly present card to the app as a Tag. Only then is a
 * PC/SC context open, so pcscd (started on demand, --auto-exit) can turn the NFC field off
 * otherwise. Card emulation, NDEF push and raw NFC-A/B/F/V frames are not available.
 */
public class NfcAdapter {
	private static final String TAG = "NfcAdapter";

	public static final String ACTION_NDEF_DISCOVERED = "android.nfc.action.NDEF_DISCOVERED";
	public static final String ACTION_TECH_DISCOVERED = "android.nfc.action.TECH_DISCOVERED";
	public static final String ACTION_TAG_DISCOVERED = "android.nfc.action.TAG_DISCOVERED";
	public static final String ACTION_ADAPTER_STATE_CHANGED = "android.nfc.action.ADAPTER_STATE_CHANGED";
	public static final String ACTION_PREFERRED_PAYMENT_CHANGED = "android.nfc.action.PREFERRED_PAYMENT_CHANGED";
	public static final String ACTION_TRANSACTION_DETECTED = "android.nfc.action.TRANSACTION_DETECTED";
	public static final String EXTRA_TAG = "android.nfc.extra.TAG";
	public static final String EXTRA_NDEF_MESSAGES = "android.nfc.extra.NDEF_MESSAGES";
	public static final String EXTRA_ID = "android.nfc.extra.ID";
	public static final String EXTRA_ADAPTER_STATE = "android.nfc.extra.ADAPTER_STATE";
	public static final String EXTRA_READER_PRESENCE_CHECK_DELAY = "presence";
	public static final int STATE_OFF = 1;
	public static final int STATE_TURNING_ON = 2;
	public static final int STATE_ON = 3;
	public static final int STATE_TURNING_OFF = 4;
	public static final int FLAG_READER_NFC_A = 0x1;
	public static final int FLAG_READER_NFC_B = 0x2;
	public static final int FLAG_READER_NFC_F = 0x4;
	public static final int FLAG_READER_NFC_V = 0x8;
	public static final int FLAG_READER_NFC_BARCODE = 0x10;
	public static final int FLAG_READER_SKIP_NDEF_CHECK = 0x80;
	public static final int FLAG_READER_NO_PLATFORM_SOUNDS = 0x100;

	public interface ReaderCallback {
		public void onTagDiscovered(Tag tag);
	}

	private static final NfcAdapter adapter = new NfcAdapter();
	private static final long POLL_INTERVAL_MS = 250;

	private Discovery discovery;

	private NfcAdapter() {}

	/** an adapter when pcscd is reachable, like a phone with NFC hardware; null otherwise */
	public static NfcAdapter getDefaultAdapter(Context context) {
		long pcsc = PcscBackend.nativeEstablishContext();
		if (pcsc == 0)
			return null;
		PcscBackend.nativeReleaseContext(pcsc);
		return adapter;
	}

	//@UnsupportedAppUsage
	public static NfcAdapter getDefaultAdapter() {
		return getDefaultAdapter(null);
	}

	/** NFC is "on" when pcscd has a reader (for the phone's chip: the IFD handler is loaded) */
	public boolean isEnabled() {
		long pcsc = PcscBackend.nativeEstablishContext();
		if (pcsc == 0)
			return false;
		boolean enabled = PcscBackend.nativeListReaders(pcsc).length > 0;
		PcscBackend.nativeReleaseContext(pcsc);
		return enabled;
	}

	/** @hide */
	public int getAdapterState() {
		return isEnabled() ? STATE_ON : STATE_OFF;
	}

	public void enableReaderMode(Activity activity, ReaderCallback callback, int flags, Bundle extras) {
		start(new Discovery(activity, callback, null, null));
	}

	public void disableReaderMode(Activity activity) {
		stop(activity);
	}

	public void enableForegroundDispatch(Activity activity, PendingIntent intent, IntentFilter[] filters, String[][] techLists) {
		start(new Discovery(activity, null, intent, techLists));
	}

	public void disableForegroundDispatch(Activity activity) {
		stop(activity);
	}

	public boolean isSecureNfcSupported() {
		return false;
	}

	public boolean isSecureNfcEnabled() {
		return false;
	}

	/** Android Beam is gone since API 29 */
	public boolean isNdefPushEnabled() {
		return false;
	}

	private synchronized void start(Discovery next) {
		if (discovery != null)
			discovery.finish();
		discovery = next;
		discovery.start();
	}

	private synchronized void stop(Activity activity) {
		if (discovery != null && discovery.activity == activity) {
			discovery.finish();
			discovery = null;
		}
	}

	/* watches the PC/SC readers while reader mode or foreground dispatch is on */
	private static class Discovery extends Thread {
		final Activity activity;
		final ReaderCallback callback;
		final PendingIntent pending_intent;
		final String[][] tech_lists;
		private volatile boolean running = true;
		private final Map<String, PcscBackend.Card> cards = new HashMap<>();

		Discovery(Activity activity, ReaderCallback callback, PendingIntent pending_intent, String[][] tech_lists) {
			super("NfcDiscovery");
			setDaemon(true);
			this.activity = activity;
			this.callback = callback;
			this.pending_intent = pending_intent;
			this.tech_lists = tech_lists;
		}

		void finish() {
			running = false;
			interrupt();
		}

		@Override
		public void run() {
			long pcsc = PcscBackend.nativeEstablishContext();
			if (pcsc == 0) {
				Slog.w(TAG, "no PC/SC: pcscd not reachable");
				return;
			}
			try {
				while (running) {
					poll(pcsc);
					try {
						Thread.sleep(POLL_INTERVAL_MS);
					} catch (InterruptedException e) {
					}
				}
			} finally {
				for (PcscBackend.Card card : cards.values()) {
					card.lost = true;
					card.disconnect();
				}
				cards.clear();
				PcscBackend.nativeReleaseContext(pcsc);
			}
		}

		private void poll(long pcsc) {
			for (String reader : PcscBackend.nativeListReaders(pcsc)) {
				PcscBackend.Card card = cards.get(reader);
				if (card != null) {
					if (!card.isPresent(pcsc)) {
						card.lost = true;
						card.disconnect();
						cards.remove(reader);
					}
					continue;
				}
				byte[] atr = PcscBackend.nativeCardAtr(pcsc, reader);
				if (atr == null)
					continue;
				try {
					card = PcscBackend.connect(pcsc, reader, atr);
				} catch (IOException e) {
					Slog.w(TAG, "card under " + reader + ": " + e);
					continue;
				}
				cards.put(reader, card);
				if (card.atlIsType2()) {
					deliver(type2Tag(card));
					continue;
				}
				/* otherwise an ISO-DEP card; whether it is NFC-A or NFC-B cannot be told
				 * from the ATR, and NFC-A is by far the more common */
				deliver(new Tag(readId(card), new String[] {"android.nfc.tech.IsoDep", "android.nfc.tech.NfcA"}, card));
			}
		}

		/* A Type 2 tag (MIFARE Ultralight, NTAG): its NDEF message is read now, as Android
		 * does, and kept with the tag */
		private static Tag type2Tag(final PcscBackend.Card card) {
			Type2Tag.Ndef ndef = null;
			try {
				ndef = Type2Tag.readNdef(new Type2Tag.Io() {
					@Override
					public byte[] transceive(byte[] command) throws IOException {
						return card.transceiveRaw(command);
					}
				});
			} catch (IOException e) {
				Slog.w(TAG, "reading NDEF from the Type 2 tag: " + e);
			}
			String[] techs = ndef != null
			    ? new String[] {"android.nfc.tech.NfcA", "android.nfc.tech.MifareUltralight", "android.nfc.tech.Ndef"}
			    : new String[] {"android.nfc.tech.NfcA", "android.nfc.tech.MifareUltralight"};
			Tag tag = new Tag(readId(card), techs, card);
			tag.ndef = ndef;
			return tag;
		}

		/* PC/SC part 3 GET DATA (UID) where the reader supports it; otherwise a random UID,
		 * as many ISO-DEP cards (the German eID among them) send anyway */
		private static byte[] readId(PcscBackend.Card card) {
			try {
				byte[] response = card.transmit(new byte[] {(byte)0xff, (byte)0xca, 0, 0, 0});
				int n = response.length;
				if (n > 2 && response[n - 2] == (byte)0x90 && response[n - 1] == 0) {
					byte[] id = new byte[n - 2];
					System.arraycopy(response, 0, id, 0, n - 2);
					return id;
				}
			} catch (IOException e) {
			}
			byte[] id = new byte[4];
			new Random().nextBytes(id);
			id[0] = 0x08; // first byte of a random NFC-A UID (ISO 14443-3)
			return id;
		}

		private void deliver(Tag tag) {
			Slog.i(TAG, "tag discovered: " + tag);
			if (callback != null) {
				// Android calls it on a binder thread, not on the UI thread
				new Thread(new Runnable() {
					@Override
					public void run() {
						callback.onTagDiscovered(tag);
					}
				}, "NfcReaderCallback").start();
				return;
			}
			Intent intent = new Intent(pending_intent.atlGetIntent());
			intent.setAction(tech_lists != null ? ACTION_TECH_DISCOVERED : ACTION_TAG_DISCOVERED);
			intent.putExtra(EXTRA_TAG, tag);
			intent.putExtra(EXTRA_ID, tag.getId());
			activity.runOnUiThread(new Runnable() {
				@Override
				public void run() {
					activity.atlDeliverNewIntent(intent);
				}
			});
		}
	}
}
