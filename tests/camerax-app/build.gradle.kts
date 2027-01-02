// Test app of the CI camera test (tools/ci-smoke/camera.sh): CameraX preview, analysis and capture.
plugins {
	id("com.android.application") version "8.7.3"
}

android {
	namespace = "de.nexumia.atl.camerax"
	compileSdk = 36
	defaultConfig {
		applicationId = "de.nexumia.atl.camerax"
		minSdk = 23
		targetSdk = 35
		versionCode = 1
		versionName = "1"
	}
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
}

dependencies {
	val camerax = "1.6.2"
	implementation("androidx.camera:camera-camera2:$camerax")
	implementation("androidx.camera:camera-lifecycle:$camerax")
	implementation("androidx.camera:camera-view:$camerax")
	implementation("androidx.activity:activity:1.9.3")
}
