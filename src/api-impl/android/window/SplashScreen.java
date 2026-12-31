package android.window;

/* API 31; Activity.getSplashScreen() */
public interface SplashScreen {
	interface OnExitAnimationListener {
		void onSplashScreenExit(SplashScreenView view);
	}

	void setOnExitAnimationListener(OnExitAnimationListener listener);

	void clearOnExitAnimationListener();

	void setSplashScreenTheme(int themeId);

	int getSplashScreenTheme();
}
