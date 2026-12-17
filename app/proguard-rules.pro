# YVGPSCAM Play Console Release ProGuard / R8 Rules

-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Preserve app BuildConfig and Manifest components
-keep class in.yourview.yvgpscam.BuildConfig { *; }
-keep class in.yourview.yvgpscam.MainActivity { *; }
-keep class in.yourview.yvgpscam.util.AppUpdateCheckJobService { *; }
-keep class in.yourview.yvgpscam.util.AppUpdateReplacedReceiver { *; }
-keep class in.yourview.yvgpscam.work.** { *; }

# Preserve @Serializable Navigation routes & models (kotlinx.serialization + R8 full mode)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class in.yourview.yvgpscam.** {
    *** Companion;
    *** INSTANCE;
}
-keepclasseswithmembers class in.yourview.yvgpscam.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class in.yourview.yvgpscam.**$serializer { *; }
-keep class in.yourview.yvgpscam.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class in.yourview.yvgpscam.** { *; }
-keepclassmembers class * implements kotlinx.serialization.KSerializer {
    public *;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static final <1>$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class in.yourview.yvgpscam.CameraRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.GalleryRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.StampStudioRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.TemplatePickerRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.LocationsRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.SettingsRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.ImageOnMapRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.OfflineMapsRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.CloudSyncRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.FileNameRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.PdfReportRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.PhotoDetailRoute { *; }
-keep,includedescriptorclasses class in.yourview.yvgpscam.data.model.ManualLocationItem { *; }

# Preserve enum values() / valueOf() for reflection & state serialization
-keepclassmembers enum in.yourview.yvgpscam.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room entities, DAOs, and generated database impl (keep <init>() constructor for Room reflection)
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class in.yourview.yvgpscam.data.local.*_Impl* { *; }
-dontwarn androidx.room.paging.**

# Lifecycle, Navigation Compose & DataStore
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keep class * implements androidx.lifecycle.ViewModelProvider$Factory { *; }
-keep class androidx.navigation.** { *; }

# Jetpack Credential Manager & Google Identity
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Play Core In-App Updates & Play Services (Maps, Location, Auth, Ads)
-keep class com.google.android.play.core.** { *; }
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.ads.** { *; }
-keep class com.google.android.gms.location.** { *; }
-keep class com.google.android.gms.maps.** { *; }
-keep class com.google.maps.android.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# OkHttp / Okio / Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 Transformer & CameraX (including Camera2Config$DefaultProvider manifest metadata)
-keep class androidx.media3.** { *; }
-keep class androidx.camera.** { *; }
-keepclassmembers class * implements androidx.camera.core.CameraXConfig$Provider {
    public <init>(...);
}
