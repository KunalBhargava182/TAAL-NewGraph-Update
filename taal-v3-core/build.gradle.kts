// taal-v3-core — TAAL v3 audio engine SDK (no screens). Ships as taal-core.aar, version 3.0.0.
//
// DROP-IN UPGRADE of the March 21, 2026 taal-core SDK: same package (com.musediagnostics.taal)
// and the same public classes and signatures (see docs/taal-v3/TAAL_V3_SDK_COMPATIBILITY.md).
// Standalone copy: the in-repo apps keep using :taal-core, so nothing here can break them.
// Adds: Clean Graph display filter, PcgScale graph maths, WAV decoding and heart-sound
// segmentation (algorithm + ONNX model).
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.musediagnostics.taal"
    compileSdk = 34

    defaultConfig {
        // 26 (March SDK: 24): ONNX Runtime (heart-sound segmentation) needs API 26+.
        minSdk = 26
        aarMetadata { minCompileSdk = 34 }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "SDK_VERSION", "\"3.0.0\"")
    }

    buildTypes {
        release {
            // Obfuscated: the public API (proguard-rules.pro) keeps its names, internals are
            // renamed/shrunk. Debug builds stay readable for development.
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // Interface methods with a body (e.g. the v3 additions to TaalRecorder.OnInfoListener)
        // become real Java default methods, so Java clients written for the March SDK that
        // implement only the 2 original methods still compile.
        freeCompilerArgs += "-Xjvm-default=all"
    }

    sourceSets["main"].java.srcDirs("src/main/java", "src/main/kotlin")
    sourceSets["test"].java.srcDirs("src/test/java", "src/test/kotlin")

    // Keep the .onnx model uncompressed so it can be read directly.
    androidResources { noCompress += "onnx" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")

    // Heart-sound segmentation runtime. A client using the .aar FILE must declare this itself
    // (AAR files carry no dependency metadata); the integration guide says so.
    // 1.29.0: needed for the model's ONNX IR v10 and the 16KB-page fix (Android 15/16).
    api("com.microsoft.onnxruntime:onnxruntime-android:1.29.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation(kotlin("test-junit"))
}
