rootProject.name = "android51"

dependencyResolutionManagement {
	repositories {
		google()
		mavenCentral()
	}

	versionCatalogs {
		create("libs") {
			from(files("../gradle/libs.versions.toml"))
		}
	}
}
