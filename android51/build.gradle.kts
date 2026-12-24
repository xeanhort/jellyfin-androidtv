plugins {
	`kotlin-dsl`
}

kotlin {
	jvmToolchain {
		languageVersion.set(JavaLanguageVersion.of(libs.versions.java.jdk.get()))
	}
}

dependencies {
	// The Android plugin brings both when the app is built
	compileOnly("com.android.tools.build:gradle-api:${libs.versions.android.gradle.get()}")
	compileOnly("org.ow2.asm:asm-commons:9.8")
}

gradlePlugin {
	plugins {
		create("android51") {
			id = "android51"
			implementationClass = "Android51Plugin"
		}
	}
}
