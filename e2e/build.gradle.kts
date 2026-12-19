import org.yaml.snakeyaml.Yaml

plugins {
	alias(libs.plugins.kotlin.jvm)
}

buildscript {
	dependencies { classpath(libs.snakeyaml) }
}

dependencies {
	testImplementation(libs.junit)
	testImplementation(libs.testcontainers)
}

val cfg: Map<String, Map<String, Any>> = Yaml().load(rootProject.file("cfg.yml").readText())

tasks.test {
	// Reason: the instrumentation APKs must be on the device before the test drives them
	dependsOn(":app:installProdDebug", ":app:installProdDebugAndroidTest")
	systemProperty("payServerImage", cfg.getValue("payServer").getValue("image").toString())
	// Reason: always talks to the attached device and fresh containers; a cached pass proves nothing
	outputs.upToDateWhen { false }
	testLogging { showStandardStreams = true }
}
