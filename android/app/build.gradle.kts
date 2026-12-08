plugins {
    id("com.android.application")
}
android {
    namespace = "org.serviteur.android"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "org.serviteur.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.1.6"
    }
    // Keep one codebase and two explicit feature sets. The core APK has
    // no Android Accessibility service component in its merged manifest.
    flavorDimensions += "featureSet"
    productFlavors {
        create("core") {
            dimension = "featureSet"
            resValue("string", "serviteur_app_name", "Android Serviteur Core")
        }
        create("full") {
            dimension = "featureSet"
            resValue("string", "serviteur_app_name", "Android Serviteur")
        }
    }
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.mozilla.geckoview:geckoview:161.0.20261130185826")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.google.firebase:firebase-messaging:26.0.2")
    testImplementation("junit:junit:4.13.2")
}
