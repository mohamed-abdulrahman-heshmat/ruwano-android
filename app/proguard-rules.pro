# Ruwano release rules. The app's own code uses no reflection; these keep the native-backed libraries whole.

# MediaPipe tasks: classes are looked up from native code, and its protobuf-lite messages by field name.
-keep class com.google.mediapipe.** { *; }
# Checked 2026-12 (r8-analyzer review): protobuf-javalite 4.28.2 ships no consumer keep rules, so this field rule is
# not redundant. It is the same rule protobuf documents for lite builds.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
# MediaPipe logs through Flogger, which finds its caller by class name on the stack; renamed, it throws
# at start-up and no model loads (seen on the first R8 build).
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn javax.lang.model.**
-dontwarn autovalue.shaded.**
-dontwarn com.google.auto.value.**

# ONNX Runtime (the judges and the face detector): JNI calls back into these classes by name.
# Checked 2026-12 (r8-analyzer review): onnxruntime-android 1.22.0 ships no consumer keep rules (no proguard.txt in
# the AAR), so this package keep is needed. Its Java layer is small (about 110 KB), so the cost is low.
-keep class ai.onnxruntime.** { *; }

# LiteRT / TensorFlow Lite (explicit-picture model): JNI.
# Not yet checked whether LiteRT 1.4.2 or MediaPipe 0.10.29 ship consumer rules that make the package keeps above and
# below redundant. Narrow them only with an R8 release build run on a phone (the first R8 build lost every model).
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn org.tensorflow.lite.**
-dontwarn com.google.ai.edge.litert.**

# Debug and verbose log lines are removed from release builds.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}

# Readable crash reports: keep line numbers, hide source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
