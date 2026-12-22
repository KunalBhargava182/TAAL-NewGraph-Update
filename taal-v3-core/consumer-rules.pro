# Consumer R8 rules inside taal-core.aar (3.0.0): applied automatically to the client app's
# release build, so clients need no SDK-specific R8 config.

# ONNX Runtime resolves parts of its Java API from native code.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Public API of this SDK must survive the client app's own minification.
-keep public class !com.musediagnostics.taal.uikit.**,com.musediagnostics.taal.** { public protected *; }
-keep class com.purnacardio.signal.pcg.SegmentationResult { *; }
-keep class com.purnacardio.signal.pcg.S1Result { *; }
-keep class com.purnacardio.signal.pcg.viz.** { public *; }
-keep class kotlin.Metadata { *; }
