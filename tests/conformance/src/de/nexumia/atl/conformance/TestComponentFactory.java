package de.nexumia.atl.conformance;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.content.Intent;

/** The appComponentFactory of the test APK's manifest: gives FactoryActivity its constructor argument. */
public class TestComponentFactory extends AppComponentFactory {
	@Override
	public Activity instantiateActivity(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		if (className.equals(FactoryActivity.class.getName()))
			return new FactoryActivity("from the factory");
		return super.instantiateActivity(cl, className, intent);
	}
}
