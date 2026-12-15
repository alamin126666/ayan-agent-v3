# Keep generic type signatures and annotations for Gson, Coroutines, and Compose reflection
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Preserve Gson core, TypeToken subclasses, and serialized models under R8 full mode
-keep class com.google.gson.** { *; }
-keep,allowobfuscation class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * extends com.google.gson.reflect.TypeToken {
    <init>(...);
}
-keep class * extends com.google.gson.TypeAdapter
-keep class * extends com.google.gson.TypeAdapterFactory
-keep class * extends com.google.gson.JsonSerializer
-keep class * extends com.google.gson.JsonDeserializer

# Preserve serialized data models (sessions, providers, API backups, activity steps)
-keep class com.ayan.agent.data.** { *; }
-keep class com.ayan.agent.voice.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers enum * { *; }

# Preserve ViewModel constructors invoked reflectively by Navigation/Lifecycle
-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}
-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.ViewModel {
    <init>();
}

# Preserve Termux JNI bindings and terminal emulator classes
-keep class com.termux.** { *; }
-dontwarn com.termux.**

# OkHttp / Okio / Conscrypt optional JVM warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Kotlin coroutines and metadata
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Native codec bridge
-keep class com.ayan.agent.codec.AudioCodecBridge { *; }

# Keep @JavascriptInterface bridge methods for built-in Chrome DevTools
-keepclassmembers class com.ayan.agent.data.browser.** {
    @android.webkit.JavascriptInterface <methods>;
}

# Release Security Hardening: strip verbose/debug/info logs from production bytecode
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
