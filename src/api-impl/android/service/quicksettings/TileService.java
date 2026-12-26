package android.service.quicksettings;

import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

/*
 * A quick settings tile of an app. The desktop has no place for it, so ATL
 * never binds the service: as on Android when the user did not add the tile,
 * none of the on* methods is called and requestListeningState does nothing.
 */
public class TileService extends Service {
	public static final String ACTION_QS_TILE = "android.service.quicksettings.action.QS_TILE";
	public static final String ACTION_QS_TILE_PREFERENCES = "android.service.quicksettings.action.QS_TILE_PREFERENCES";
	public static final String META_DATA_ACTIVE_TILE = "android.service.quicksettings.ACTIVE_TILE";
	public static final String META_DATA_TOGGLEABLE_TILE = "android.service.quicksettings.TOGGLEABLE_TILE";

	public void onTileAdded() {}

	public void onTileRemoved() {}

	public void onStartListening() {}

	public void onStopListening() {}

	public void onClick() {}

	@Override
	public IBinder onBind(Intent intent) {
		return new Binder();
	}

	/* null while the service is not bound, as on Android */
	public final Tile getQsTile() {
		return null;
	}

	public final boolean isLocked() {
		return false;
	}

	public final boolean isSecure() {
		return false;
	}

	public final void unlockAndRun(Runnable runnable) {
		if (runnable != null)
			runnable.run();
	}

	public final void startActivityAndCollapse(Intent intent) {
		startActivity(intent);
	}

	public final void startActivityAndCollapse(PendingIntent pendingIntent) {
		pendingIntent.send();
	}

	public static final void requestListeningState(Context context, ComponentName component) {}
}
