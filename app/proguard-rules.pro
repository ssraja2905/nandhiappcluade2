# NandhiApp Release R8 / ProGuard Rules

# Preserve stack trace line numbers, annotations, generics, and Kotlin metadata
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations
-keep class kotlin.Metadata { *; }

# Keep @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve data models, Firestore DTOs, and Room entities for reflection/serialization
-keep class com.example.data.model.** { *; }
-keep class com.example.data.firestore.** { *; }
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.data.model.** {
    <fields>;
    <methods>;
}
-keepclassmembers class com.example.data.firestore.** {
    <fields>;
    <methods>;
}
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
}

# Preserve manifest entry points (Application, Activity, FCM service, AppWidget)
-keep class com.example.NandhiApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.service.** { *; }

# Strip verbose, debug, and info logging in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Payment Gateway (Razorpay / WebViews)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.razorpay.** { *; }
-dontwarn com.razorpay.**

# Silence optional/compile-only warnings from third-party SDKs
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.android.libraries.identity.googleid.**
-dontwarn androidx.credentials.**
-dontwarn androidx.biometric.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**

# Keep Room generated database classes and Compose/Coil reflection-free usage safe
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**
-dontwarn kotlinx.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
# Never fail a release build on optional-class warnings from third-party SDKs
-ignorewarnings
