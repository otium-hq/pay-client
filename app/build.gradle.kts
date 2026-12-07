import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	id("com.android.application")
}

android {
	namespace = "hq.otium.pay"
	compileSdk = 37

	defaultConfig {
		applicationId = "hq.otium.pay"
		// Reason: ROLE_WALLET replaced the default-payment setting in Android 15 (API 35)
		minSdk = 35
		targetSdk = 37
		versionCode = 1
		versionName = "0.1.0"
		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
	}

	dependenciesInfo {
		includeInApk = false
		includeInBundle = false
	}

	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
}

kotlin {
	compilerOptions {
		jvmTarget.set(JvmTarget.JVM_17)
	}
}

dependencies {
	implementation(libs.emv.card.simulator)

	testImplementation(libs.junit)
	testImplementation(libs.json)

	androidTestImplementation(libs.androidx.test.runner)
	androidTestImplementation(libs.androidx.test.ext.junit)
}
