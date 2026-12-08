# NandhiApp Flutter Android Production R8 / ProGuard Rules
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*
-keepattributes Signature

# Preserve Flutter engine, embedding & plugins
-keep class io.flutter.app.** { *; }
-keep class io.flutter.plugin.** { *; }
-keep class io.flutter.util.** { *; }
-keep class io.flutter.view.** { *; }
-keep class io.flutter.** { *; }
-keep class io.flutter.plugins.** { *; }
-keep class io.flutter.embedding.** { *; }

# Suppress optional Play Core deferred-components references in Flutter embedding
-dontwarn com.google.android.play.core.**
-dontwarn io.flutter.embedding.engine.deferredcomponents.**
-dontwarn io.flutter.embedding.android.FlutterPlayStoreSplitApplication

# Preserve AndroidX Keep annotations
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve NandhiApp Home Screen Live Tracking Widget & MainActivity bridge
-keep class com.kenvira.nandhiapp.MainActivity { *; }
-keep class com.kenvira.nandhiapp.NandhiLiveTrackingWidgetProvider { *; }

# Strip debug/verbose logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
