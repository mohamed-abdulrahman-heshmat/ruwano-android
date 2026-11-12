# Ruwano release rules. The app's own code uses no reflection; these keep the native-backed libraries whole.

# MediaPipe tasks: classes are looked up from native code, and its protobuf-lite messages by field name.
-keep class com.google.mediapipe.** { *; }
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

# ONNX Runtime (CLIP): JNI calls back into these classes by name.
-keep class ai.onnxruntime.** { *; }

# LiteRT / TensorFlow Lite (explicit-picture model): JNI.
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
