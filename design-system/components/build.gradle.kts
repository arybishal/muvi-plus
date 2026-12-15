plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }
android { namespace = "com.muvi.designsystem.components"; compileSdk = 37; defaultConfig { minSdk = 26 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }; buildFeatures { compose = true } }
dependencies { implementation(project(":design-system:theme")); api(project(":design-system:backdrop")); implementation(platform(libs.androidx.compose.bom)); implementation(libs.androidx.ui); implementation(libs.androidx.ui.graphics); implementation(libs.androidx.ui.tooling.preview); implementation(libs.androidx.material3); implementation(libs.androidx.material.icons) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
