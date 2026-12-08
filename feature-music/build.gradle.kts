plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }
android { namespace = "com.muvi.feature.music"; compileSdk = 35; defaultConfig { minSdk = 26 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }; kotlinOptions { jvmTarget = "17" }; buildFeatures { compose = true } }
dependencies { implementation(project(":core:common")); implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:permissions")); implementation(project(":design-system:theme")); implementation(project(":design-system:components")); implementation(platform(libs.androidx.compose.bom)); implementation(libs.androidx.ui); implementation(libs.androidx.ui.graphics); implementation(libs.androidx.ui.tooling.preview); implementation(libs.androidx.material3); implementation(libs.androidx.material.icons); implementation(libs.androidx.lifecycle.viewmodel.compose); implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    testImplementation(libs.junit)
}
