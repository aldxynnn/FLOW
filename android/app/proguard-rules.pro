# FLOW R8 / ProGuard rules

# Gson & generic signatures
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes *Annotation*
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep all network DTOs, enums, and cached Session model
-keep class com.aldxynnn.flow.core.network.** { *; }
-keep class com.aldxynnn.flow.core.session.Session { *; }
-keepclassmembers enum com.aldxynnn.flow.core.network.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Retrofit 3 & Kotlin suspend functions
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**

# OkHttp 5 & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room entities, DAOs & TypeConverters
-keep class * extends androidx.room.RoomDatabase
-keep class com.aldxynnn.flow.core.local.** { *; }
-dontwarn androidx.room.**

# Hilt & WorkManager @HiltWorker
-keep class dagger.hilt.** { *; }
-keep class androidx.hilt.** { *; }
-keep class com.aldxynnn.flow.core.work.SyncWorker { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
