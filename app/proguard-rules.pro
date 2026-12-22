# Preserve line numbers for readable release crash stack traces
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Kotlin metadata & reflection (required for Moshi / Firestore Kotlin deserialization)
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.Metadata

# Firebase / Firestore models & annotations
-keep @androidx.annotation.Keep class * { *; }
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keep class com.example.models.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.ServerTimestamp *;
}

# Moshi & generated adapters
-keepclasseswithmembers class * {
    @com.squareup.moshi.JsonClass <methods>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
    @com.squareup.moshi.Json <methods>;
}
-keep class com.example.network.** { *; }
-dontwarn com.squareup.moshi.**

# Retrofit & OkHttp
-keep interface com.example.network.ApiService { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# In-App Updater & FileProvider
-keep class com.example.update.** { *; }
-keep class androidx.core.content.FileProvider { *; }

# Biometric prompt callbacks
-keep class androidx.biometric.** { *; }
