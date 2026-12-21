plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }
val signedDeveloperTest = providers.gradleProperty("signedDeveloperTest").orNull == "true"
val signedLegacyArmTest = providers.gradleProperty("signedLegacyArmTest").orNull == "true"
require(!signedLegacyArmTest || signedDeveloperTest) { "Legacy ARM coverage is limited to signed QA" }
val developerTest = providers.gradleProperty("developerTest").orNull == "true" || signedDeveloperTest
// Public AdMob identifiers for RenovateIt only. Never reuse another app's ad units.
val adsEnabled = !developerTest && providers.gradleProperty("renovateAds").orNull != "false"
val adAppId = providers.gradleProperty("renovateAdAppId").orElse("ca-app-pub-5274592019802045~4784373952").get()
val bannerId = providers.gradleProperty("renovateBannerId").orElse("ca-app-pub-5274592019802045/6825368883").get()
val interstitialId = providers.gradleProperty("renovateInterstitialId").orElse("ca-app-pub-5274592019802045/3267278159").get()
require(!adsEnabled || (!developerTest && adAppId.matches(Regex("ca-app-pub-[0-9]{16}~[0-9]{10}")) && listOf(bannerId,interstitialId).all{it.matches(Regex("ca-app-pub-[0-9]{16}/[0-9]{10}"))} && bannerId!=interstitialId && listOf(bannerId,interstitialId).all{it.substringBefore("/") == adAppId.substringBefore("~")})) {"Configure all three RenovateIt ad IDs before enabling production ads"}
val checkout = providers.gradleProperty("premiumCheckout").orNull == "true"
val signedBuild = providers.gradleProperty("renovateSigned").orNull == "true"
require(!signedDeveloperTest || (signedBuild && !checkout)) { "Signed developer test mode requires permanent signing and disabled checkout" }
val signingFile = providers.environmentVariable("RENOVATE_KEYSTORE_PATH").orNull
val storePass = providers.environmentVariable("RENOVATE_KEYSTORE_PASSWORD").orNull
val keyPass = providers.environmentVariable("RENOVATE_KEY_PASSWORD").orNull
val signingAlias = providers.environmentVariable("RENOVATE_KEY_ALIAS").orNull
require(!signedBuild || (!signingFile.isNullOrBlank() && file(signingFile).isFile && !storePass.isNullOrEmpty() && !keyPass.isNullOrEmpty() && signingAlias == "renovateit")) {"Signed RenovateIt build requires the original keystore and both passwords"}
require(!checkout || (signedBuild && !developerTest)) {"Checkout builds require the registered signing certificate; do not enable before configuring and testing the Play subscription"}
android {
    namespace = "fi.vladi.renovateit"
    compileSdk = 36
    defaultConfig {
        applicationId = "fi.vladi.renovateit"
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 36
        versionCode = 48
        versionName = "0.14.6"
        // Keep existing developer ABI defaults except for the explicitly requested legacy-device build.
        if(developerTest) ndk {
            abiFilters.add("arm64-v8a")
            if(signedLegacyArmTest) abiFilters.add("armeabi-v7a")
        }
        manifestPlaceholders["adMobAppId"] = if(adsEnabled)adAppId else "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("boolean","PRODUCTION_ADS",adsEnabled.toString())
        buildConfigField("String","AD_APP_ID","\""+(if(adsEnabled)adAppId else "ca-app-pub-3940256099942544~3347511713")+"\"")
        buildConfigField("String","BANNER_ID","\""+(if(adsEnabled)bannerId else "ca-app-pub-3940256099942544/6300978111")+"\"")
        buildConfigField("String","INTERSTITIAL_ID","\""+(if(adsEnabled)interstitialId else "ca-app-pub-3940256099942544/1033173712")+"\"")
        buildConfigField("boolean","DEVELOPER_TEST","false")
        buildConfigField("boolean","PREMIUM_CHECKOUT_ENABLED",checkout.toString())
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    signingConfigs {
        if(signedBuild)create("renovatePermanent"){
            storeFile=file(requireNotNull(signingFile));storePassword=storePass
            this.keyAlias=requireNotNull(signingAlias);keyPassword=keyPass;storeType="JKS"
        }
    }
    buildTypes {
        getByName("debug"){
            if(signedBuild)signingConfig=signingConfigs.getByName("renovatePermanent")
            buildConfigField("boolean","DEVELOPER_TEST",developerTest.toString())
            // Debug uses test ad units even with the real app ID for UMP configuration.
            // Production ad units are reserved for release builds.
            buildConfigField("String","BANNER_ID","\"ca-app-pub-3940256099942544/6300978111\"")
            buildConfigField("String","INTERSTITIAL_ID","\"ca-app-pub-3940256099942544/1033173712\"")
            if(developerTest && !signedDeveloperTest){applicationIdSuffix=".dev";versionNameSuffix="-ad-test"}
        }
        getByName("release"){
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if(signedBuild)signingConfig=signingConfigs.getByName("renovatePermanent")
            buildConfigField("boolean","DEVELOPER_TEST","false")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    bundle { language { enableSplit = false } }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation(project(":core:math"))
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation(project(":feature:tiles"))
    implementation(project(":feature:flooring"))
    implementation(project(":feature:wallpaper"))
    implementation(project(":feature:painting"))
    implementation(project(":feature:shopping"))
    implementation(project(":core:backup"))
    implementation(project(":core:ads"))
    implementation("com.google.android.gms:play-services-ads:25.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
    implementation("com.android.billingclient:billing:8.1.0")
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
