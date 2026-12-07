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
// EMV card core, built from the fork's source (git submodule)
includeBuild("emv-card-simulator/lib")
