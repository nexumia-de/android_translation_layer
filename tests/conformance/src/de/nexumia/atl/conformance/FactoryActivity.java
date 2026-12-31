package de.nexumia.atl.conformance;

import android.app.Activity;

/** An activity without a default constructor, as apps with dependency injection have (Kleinanzeigen). */
public class FactoryActivity extends Activity {
	final String argument;

	public FactoryActivity(String argument) {
		this.argument = argument;
	}
}
