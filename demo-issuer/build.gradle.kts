import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// TEST-ONLY offline issuer for the demo flavor. Plain JVM, no Android: only demoImplementation may depend on it
plugins {
	alias(libs.plugins.kotlin.jvm)
}

java {
	sourceCompatibility = JavaVersion.VERSION_17
	targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
	compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Reason: one copy of the shared vectors (from pay-server), the same files :app's tests read
sourceSets["test"].resources.srcDir("../app/src/sharedTest/resources")

dependencies {
	testImplementation(libs.junit)
	testImplementation(libs.json)
}
