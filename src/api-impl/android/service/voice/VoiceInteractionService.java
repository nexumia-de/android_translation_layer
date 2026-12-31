package android.service.voice;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/*
 * The assistant app that the user chose in the system settings. ATL has no such
 * setting, so no app is ever the active one and the service is never bound.
 */
public class VoiceInteractionService extends Service {
	public static final String SERVICE_INTERFACE = "android.service.voice.VoiceInteractionService";
	public static final String SERVICE_META_DATA = "android.voice_interaction";

	public static boolean isActiveService(Context context, ComponentName service) {
		return false;
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}

	public void onReady() {}

	public void onShutdown() {}
}
