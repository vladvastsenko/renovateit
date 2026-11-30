plugins { id("com.android.library") }
android {
    namespace = "fi.vladi.renovateit.settings"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation("androidx.datastore:datastore-preferences:1.2.0"); implementation(project(":core:math")); testImplementation("junit:junit:4.13.2") }
