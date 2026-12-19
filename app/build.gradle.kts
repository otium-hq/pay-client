import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.yaml.snakeyaml.Yaml
import java.util.zip.ZipFile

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
		// Reason: F-Droid only offers an update when versionCode grows; CI pipelines number upward
		versionCode = System.getenv("CI_PIPELINE_IID")?.toInt() ?: 1
		versionName = "0.1.0"
		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
	}

	// Reason: demo is an offline sideload build with a TEST-ONLY issuer; prod must never contain it (ProdExcludesDemoTest)
	flavorDimensions += "mode"
	productFlavors {
		create("prod") { dimension = "mode" }
		create("demo") {
			dimension = "mode"
			// Reason: installs next to prod instead of replacing it
			applicationIdSuffix = ".demo"
			versionNameSuffix = "-demo"
		}
	}

	// Reason: only the publish job has the key (decoded from OTIUM_RELEASE_KEYSTORE_B64); release builds elsewhere stay unsigned
	signingConfigs {
		System.getenv("OTIUM_RELEASE_KEYSTORE")?.let { path ->
			create("release") {
				storeFile = file(path)
				storePassword = System.getenv("OTIUM_RELEASE_KEYSTORE_PASSWORD")
				keyAlias = "otium-release"
				keyPassword = storePassword
			}
		}
	}

	buildTypes {
		release {
			signingConfig = signingConfigs.findByName("release")
		}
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

	add("demoImplementation", project(":demo-issuer"))

	testImplementation(libs.junit)
	testImplementation(libs.json)

	androidTestImplementation(libs.androidx.test.runner)
	androidTestImplementation(libs.androidx.test.ext.junit)
}

// Test tool: ./gradlew :app:virtualCard --args="<card.json> [host] [port]" serves the card to vsmartcard-vpcd
tasks.register<JavaExec>("virtualCard") {
	dependsOn("compileProdDebugUnitTestKotlin")
	mainClass.set("hq.otium.pay.VirtualCardKt")
	val classes = layout.buildDirectory.dir("intermediates/built_in_kotlinc")
	classpath = files(classes.map { it.dir("prodDebugUnitTest/compileProdDebugUnitTestKotlin/classes") }, classes.map { it.dir("prodDebug/compileProdDebugKotlin/classes") }) +
		configurations["prodDebugUnitTestRuntimeClasspath"]
}

// Reason: ProdExcludesDemoTest only knows the class names it lists; this scans the dex prod actually ships
// for the demo package and the TEST-ONLY IMK (from the shared vector), whatever they end up named
tasks.register("prodApkExcludesDemo") {
	dependsOn("assembleProdDebug")
	val apk = layout.buildDirectory.file(providers.gradleProperty("demoScanApk").orElse("outputs/apk/prod/debug/app-prod-debug.apk"))
	val vector = rootProject.file("app/src/sharedTest/resources/otium-hmac-vector.json")
	doLast {
		val imk = Regex("\"imk\": \"([0-9A-F]+)\"").find(vector.readText())!!.groupValues[1]
		val dex = ZipFile(apk.get().asFile).use { zip ->
			zip.entries().toList().filter { it.name.endsWith(".dex") }.joinToString("") { zip.getInputStream(it).readBytes().toString(Charsets.ISO_8859_1) }
		}
		val leaks = listOf("Lhq/otium/pay/demo/", "Lhq/otium/pay/Demo", imk).filter { it in dex }
		check(dex.isNotEmpty() && leaks.isEmpty()) { "prod APK carries demo code or the test IMK: $leaks" }
	}
}

// Reason: cfg.yml holds product defaults; per-machine values (the real pay-server URL) override it from cfg.local.yml
val cfgLocal = File(System.getProperty("user.home"), ".config/otium/cfg.local.yml")
val cfgDefaults: Map<String, Map<String, Any>> = Yaml().load(rootProject.file("cfg.yml").readText())
val cfgOverrides: Map<String, Map<String, Any>> = if (cfgLocal.exists()) Yaml().load(cfgLocal.readText()) ?: emptyMap() else emptyMap()
val payServerUrl = (cfgOverrides["payServer"] ?: cfgDefaults.getValue("payServer")).getValue("url").toString()

// Card setup from the laptop: ./gradlew :app:cardSetup issues a card from pay-server and stores it on the phone
tasks.register("cardSetup") {
	dependsOn("installProdDebug", "installProdDebugAndroidTest")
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
