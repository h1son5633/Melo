# Melo R8 rules (blueprint: Songguo proguard-rules.pro)
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*, InnerClasses, EnclosingMethod
-repackageclasses ''
-allowaccessmodification
-obfuscationdictionary proguard-dictionary.txt

# Room generated code
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Entity class * { *; }
-keep class **_Impl { *; }

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ComponentSupplier { *; }

# WebView verification bridge (Kugou sign-in)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Kyant Backdrop / Shapes
-keep class com.kyant.backdrop.** { *; }
-keep class com.kyant.shapes.** { *; }

# Media3 / ExoPlayer
-dontwarn com.google.android.exoplayer2.**
-dontwarn androidx.media3.**

# OkHttp / Okio / Conscrypt optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Strip verbose/debug logging in release
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
}
