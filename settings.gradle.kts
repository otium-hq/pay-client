pluginManagement {
	repositories {
		google()
		mavenCentral()
		gradlePluginPortal()
	}
}

dependencyResolutionManagement {
	repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
	repositories {
		google()
		mavenCentral()
	}
}

rootProject.name = "OTIUM-Pay"
include(":app")
// Device + container end-to-end tests; need a phone or emulator attached (./gradlew :e2e:test)
include(":e2e")
// TEST-ONLY offline issuer for the demo flavor (./gradlew :demo-issuer:test)
include(":demo-issuer")
// EMV card core, built from the fork's source (git submodule)
includeBuild("emv-card-simulator/lib")
