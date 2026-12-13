plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.guitartuner"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.guitartuner"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // You can enable minification / proguard here if needed
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.recyclerview)

    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)


    // Firebase
    implementation("com.google.firebase:firebase-messaging:23.4.0")
    implementation("com.google.firebase:firebase-analytics:21.5.0")
    // Google Play Billing
    implementation("com.android.billingclient:billing:6.0.1")
    // WorkManager
    implementation("androidx.work:work-runtime:2.9.0")
    // Ads (AdMob is libs.play.services.ads above). The Yandex Mobile Ads 7.0.0 and AppMetrica
    // SDKs were removed: the app does not use them, and Yandex Ads 7.0.0 starts by itself and
    // crashes on new Android versions ("protocol TLSv1 is not supported").
    implementation("com.google.android.gms:play-services-ads-identifier:18.0.1")
    implementation("com.facebook.android:audience-network-sdk:6.14.0")
    implementation("com.applovin:applovin-sdk:12.3.0")
    // Profile Installer
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")

    testImplementation(libs.junit)
    // Android's org.json is a stub in local unit tests; use the real library there.
    testImplementation(libs.org.json)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
