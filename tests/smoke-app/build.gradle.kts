// Test app of the CI smoke test (tools/ci-smoke): a SurfaceView inside Jetpack Compose.
plugins {
	id("com.android.application") version "8.7.3"
	id("org.jetbrains.kotlin.android") version "2.0.21"
	id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

android {
	namespace = "de.nexumia.atl.smoke"
	compileSdk = 35
	defaultConfig {
		applicationId = "de.nexumia.atl.smoke"
		minSdk = 23
		targetSdk = 35
		versionCode = 1
		versionName = "1"
	}
	buildFeatures { compose = true }
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
	kotlinOptions { jvmTarget = "17" }
}

dependencies {
	implementation(platform("androidx.compose:compose-bom:2024.12.01"))
	implementation("androidx.activity:activity-compose:1.9.3")
	implementation("androidx.compose.foundation:foundation")
	implementation("androidx.compose.ui:ui")
}
