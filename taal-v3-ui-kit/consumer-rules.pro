# Consumer R8 rules inside taal-ui-kit.aar (3.0.0): applied to the client app's release build.

# Public API (entry activities, options, utilities, reusable views).
-keep public class com.musediagnostics.taal.uikit.** { public protected *; }

# Screens are created by class name from the navigation graph.
-keepnames class com.musediagnostics.taal.uikit.** extends androidx.fragment.app.Fragment
-keep class com.musediagnostics.taal.uikit.** extends androidx.fragment.app.Fragment { <init>(); }
-keep class com.musediagnostics.taal.uikit.** extends androidx.lifecycle.ViewModel { <init>(); }

# MPAndroidChart (waveform trace).
-dontwarn com.github.mikephil.charting.**
