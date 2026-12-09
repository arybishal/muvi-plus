plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
        alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
}

// Hilt's javac step reads Kotlin metadata from the compiled classes. Its own
// bundled kotlin-metadata-jvm stops at 2.3.0, so it rejects the 2.4 metadata
// that the Kotlin 2.4.10 toolchain writes. Keep the reader in step with Kotlin.
allprojects {
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
                useVersion(libs.versions.kotlin.get())
            }
        }
    }
}
