package android.content;

import android.os.IBinder;

public interface ServiceConnection {
	public void onServiceConnected(ComponentName name, IBinder service);
	public default void onServiceDisconnected(ComponentName name) {}
	public default void onBindingDied(ComponentName name) {}
	public default void onNullBinding(ComponentName name) {}
}
