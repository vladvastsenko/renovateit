plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "fi.vladi.renovateit"
    compileSdk = 36
    defaultConfig {
        applicationId = "fi.vladi.renovateit"
        minSdk = 26
        targetSdk = 36
        versionCode = 18
        versionName = "0.9.9"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    bundle { language { enableSplit = false } }
}
dependencies {
    implementation(project(":core:math"))
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation(project(":feature:tiles"))
    implementation(project(":feature:flooring"))
    implementation(project(":feature:wallpaper"))
    implementation(project(":feature:painting"))
    implementation(project(":feature:shopping"))
    implementation(project(":core:backup"))
    implementation(project(":core:ads"))
    implementation("org.locationtech.jts:jts-core:1.20.0")
    implementation(project(":core:geometry"))
    implementation(project(":core:database"))
    implementation(project(":core:settings"))
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
}
