plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android) }
android { namespace = "com.muvi.core.database"; compileSdk = 37; defaultConfig { minSdk = 26; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }; testOptions { unitTests.isReturnDefaultValues = true; unitTests.all { it.maxParallelForks = 1 } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
dependencies { implementation(project(":core:common")); implementation(project(":core:model")); implementation(libs.kotlinx.coroutines.android); testImplementation(libs.junit); androidTestImplementation(libs.androidx.junit); androidTestImplementation(libs.androidx.espresso.core) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
