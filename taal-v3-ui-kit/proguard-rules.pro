# R8 rules for building taal-v3-ui-kit (taal-ui-kit.aar 3.0.0) itself (release = obfuscated).

-dontusemixedcaseclassnames
-repackageclasses 'com.musediagnostics.o.v3uikit'

-keep class kotlin.Metadata { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-dontwarn java.lang.invoke.StringConcatFactory

# ---- Public API (March 21 entry points + v3 additions) ----
-keep public class com.musediagnostics.taal.uikit.TaalRecorderActivity { public *; }
-keep public class com.musediagnostics.taal.uikit.TaalRecorderActivity$Companion { public *; }
-keep public class com.musediagnostics.taal.uikit.TaalPlayerActivity { public *; }
-keep public class com.musediagnostics.taal.uikit.TaalPlayerActivity$Companion { public *; }
-keep public class com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity { public *; }
-keep public class com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity$Companion { public *; }
-keep public class com.musediagnostics.taal.uikit.TaalHostActivity { public protected *; }
-keep public class com.musediagnostics.taal.uikit.TaalUiOptions { *; }
-keep public class com.musediagnostics.taal.uikit.TaalUiOptions$* { *; }
-keep public class com.musediagnostics.taal.uikit.TaalUiKit { public *; }
# March 21 public utilities
-keep public class com.musediagnostics.taal.uikit.util.WavCropper { public *; }
-keep public class com.musediagnostics.taal.uikit.dsp.HeartBpmCalculator { public *; }
# Reusable views for clients building their own screens
-keep public class com.musediagnostics.taal.uikit.graph.** { public protected *; }
-keep public class com.musediagnostics.taal.uikit.segmentation.PcgSegmentationView { public protected *; }

# ---- Screens are created by name from the navigation graph: keep names, obfuscate bodies ----
-keepnames class com.musediagnostics.taal.uikit.** extends androidx.fragment.app.Fragment
-keep class com.musediagnostics.taal.uikit.** extends androidx.fragment.app.Fragment { <init>(); }
-keep class com.musediagnostics.taal.uikit.** extends androidx.lifecycle.ViewModel { <init>(); }

# ---- Dependencies (resolved by the client app) ----
-dontwarn com.github.mikephil.charting.**
-dontwarn ai.onnxruntime.**

# ---- Strip verbose/debug/info logging from the shipped AAR ----
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
