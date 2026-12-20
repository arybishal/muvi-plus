plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }
android { namespace = "com.muvi.feature.video"; compileSdk = 37; defaultConfig { minSdk = 26 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }; buildFeatures { compose = true } }
dependencies { implementation(project(":core:common")); implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:permissions")); implementation(project(":design-system:theme")); implementation(project(":design-system:components")); implementation(platform(libs.androidx.compose.bom)); implementation(libs.androidx.ui); implementation(libs.androidx.ui.graphics); implementation(libs.androidx.ui.tooling.preview); implementation(libs.androidx.material3); implementation(libs.androidx.material.icons); implementation(libs.androidx.lifecycle.viewmodel.compose); implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.libvlc)
    // Network shares: FTP/FTPS, SFTP and SMB browsing.
    implementation(libs.commons.net); implementation(libs.jsch); implementation(libs.jcifs.ng)
    testImplementation(libs.junit) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
