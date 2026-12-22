// taal-v3-ui-kit — TAAL v3 pre-built screens. Ships as taal-ui-kit.aar, version 3.0.0, with
// taal-core.aar 3.0.0 (:taal-v3-core).
//
// DROP-IN UPGRADE of the March 21, 2026 taal-ui-kit: same package (com.musediagnostics.taal.uikit),
// same TaalRecorderActivity / TaalPlayerActivity entry points, extras and result (see
// docs/taal-v3/TAAL_V3_SDK_COMPATIBILITY.md). Screens are the v3 app's PcgScale flow; every
// feature can be switched off with TaalUiOptions.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.musediagnostics.taal.uikit"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        aarMetadata { minCompileSdk = 34 }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            // Obfuscated: the public API (entry activities, TaalUiOptions, TaalUiKit, graph
            // views, March utilities) keeps its names; screens and internals are renamed.
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-Xjvm-default=all"
    }

    buildFeatures { viewBinding = true }

    // Every new resource is named tuk_* so it can't collide with the client app's resources.
    // The one exception is the March 21 theme name Theme.TaalUiKit, kept for compatibility.
    resourcePrefix = "tuk_"
}

dependencies {
    api(project(":taal-v3-core"))

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")

    // Waveform trace (JitPack) — `api` because the public PcgScaleWaveformView exposes its LineChart.
    api("com.github.PhilJay:MPAndroidChart:v3.1.0")

    testImplementation("junit:junit:4.13.2")
}
