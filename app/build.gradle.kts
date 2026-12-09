import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.yaml.snakeyaml.Yaml

buildscript {
	dependencies { classpath(libs.snakeyaml) }
}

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

	// Reason: pay-server's reference (WrappedKeyServer, the otium-hmac vector) serves both JVM and device tests
	sourceSets {
		getByName("test") {
			kotlin.srcDir("src/sharedTest/java")
			resources.srcDir("src/sharedTest/resources")
		}
		getByName("androidTest") {
			kotlin.srcDir("src/sharedTest/java")
			assets.srcDir("src/sharedTest/resources")
		}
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

// Test tool: ./gradlew :app:virtualCard --args="<card.json> [host] [port]" serves the card to vsmartcard-vpcd
tasks.register<JavaExec>("virtualCard") {
	dependsOn("compileDebugUnitTestKotlin")
	mainClass.set("hq.otium.pay.VirtualCardKt")
	val classes = layout.buildDirectory.dir("intermediates/built_in_kotlinc")
	classpath = files(classes.map { it.dir("debugUnitTest/compileDebugUnitTestKotlin/classes") }, classes.map { it.dir("debug/compileDebugKotlin/classes") }) +
		configurations["debugUnitTestRuntimeClasspath"]
}

// Reason: cfg.yml holds product defaults; per-machine values (the real pay-server URL) override it from cfg.local.yml
val cfgLocal = File(System.getProperty("user.home"), ".config/otium/cfg.local.yml")
val cfgDefaults: Map<String, Map<String, Any>> = Yaml().load(rootProject.file("cfg.yml").readText())
val cfgOverrides: Map<String, Map<String, Any>> = if (cfgLocal.exists()) Yaml().load(cfgLocal.readText()) ?: emptyMap() else emptyMap()
val payServerUrl = (cfgOverrides["payServer"] ?: cfgDefaults.getValue("payServer")).getValue("url").toString()

// Card setup from the laptop: ./gradlew :app:cardSetup issues a card from pay-server and stores it on the phone
tasks.register("cardSetup") {
	dependsOn("installDebug", "installDebugAndroidTest")
	val exec = providers
	val url = payServerUrl // Reason: doLast must not reach into the build script (configuration cache)
	doLast {
		val token = System.getenv("PAY_OWNER_TOKEN") ?: error("PAY_OWNER_TOKEN not set")
		val output = exec.exec {
			commandLine("adb", "shell", "am", "instrument", "-w", "-e", "class", "hq.otium.pay.CardSetupTest",
				"-e", "payServerUrl", url, "-e", "payServerToken", token, "hq.otium.pay.test/androidx.test.runner.AndroidJUnitRunner")
		}.standardOutput.asText.get()
		println(output)
		// Reason: am instrument exits 0 even when the test fails
		check("OK (1 test)" in output) { "card setup failed" }
	}
}
