// Client app written ONLY from the March 21, 2026 TAAL SDK integration guide.
// Build with -Psdk=march (the March AARs) or -Psdk=v3 (the v3 AARs). The code is the same.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val sdk = (findProperty("sdk") as String?) ?: "v3"

android {
    namespace = "com.example.taalclient"
    val target = ((findProperty("target") as String?) ?: "34").toInt()
    compileSdk = maxOf(34, target)
    defaultConfig {
        applicationId = "com.example.taalclient"
        // March guide: 24. v3 needs 26 (the one documented change).
        minSdk = if (sdk == "v3") 26 else 24
        targetSdk = target
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    // The guide's v3-only examples compile only against the v3 AARs.
    if (sdk == "v3") sourceSets["main"].java.srcDir("src/v3only/java")
}

dependencies {
    implementation(files("libs/$sdk/taal-core.aar"))
    implementation(files("libs/$sdk/taal-ui-kit.aar"))

    // Exactly the list from the March guide (Step 3)
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("com.google.android.material:material:1.11.0")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

    // v3 only: the new lines the upgrade guide adds
    if (sdk == "v3") {
        implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0")
        implementation("androidx.cardview:cardview:1.0.0")
        implementation("androidx.viewpager2:viewpager2:1.0.0")
        implementation("androidx.databinding:viewbinding:8.8.1")
    }
}
