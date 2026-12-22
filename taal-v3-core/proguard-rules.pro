# R8 rules for building taal-v3-core (taal-core.aar 3.0.0) itself (release = obfuscated).
#
# Everything under com.musediagnostics.taal (except the ui-kit package) keeps its public names:
# that covers the whole March 21 public API (TaalRecorder, TaalPlayer, PreFilter, RecorderState,
# exceptions, TaalAudioCapture, AudioFilterEngine, SurrUtils, TaalConnectionBroadcastReceiver)
# plus the v3 classes taal-ui-kit uses. Private members and pure internals are renamed/shrunk.

-dontusemixedcaseclassnames
# Obfuscated classes go into this SDK's own package (no top-level a.a / b.c clashes).
-repackageclasses 'com.musediagnostics.o.v3core'

-keep class kotlin.Metadata { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ---- Public API ----
# PcgSpectralGate is an internal stage of PcgDisplayFilter and is obfuscated.
-keep class !com.musediagnostics.taal.uikit.**,!com.musediagnostics.taal.dsp.PcgSpectralGate,!com.musediagnostics.taal.dsp.PcgSpectralGate$*,com.musediagnostics.taal.** {
    public protected *;
}
-keep enum com.musediagnostics.taal.** { *; }
# Kotlin "access$" bridges and Companion objects of kept classes
-keepclassmembers class com.musediagnostics.taal.** { public static ** Companion; }

# ---- Segmentation types used by taal-ui-kit ----
-keep class com.purnacardio.signal.pcg.SegmentationResult { *; }
-keep class com.purnacardio.signal.pcg.S1Result { *; }
-keep class com.purnacardio.signal.pcg.viz.** { public *; }

-dontwarn java.lang.invoke.StringConcatFactory

# ---- ONNX Runtime (called back from native code) ----
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# ---- Strip verbose/debug/info logging from the shipped AAR (warnings/errors kept) ----
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
