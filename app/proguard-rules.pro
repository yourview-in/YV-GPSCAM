# YVGPSCAM Play Console Release ProGuard / R8 Rules

-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Preserve app BuildConfig and Manifest components
-keep class in.yourview.yvgpscam.BuildConfig { *; }
-keep class in.yourview.yvgpscam.MainActivity { *; }
-keep class in.yourview.yvgpscam.util.AppUpdateCheckJobService { *; }
-keep class in.yourview.yvgpscam.util.AppUpdateReplacedReceiver { *; }
-keep class in.yourview.yvgpscam.work.** { *; }

# Preserve @Serializable Navigation routes & models (kotlinx.serialization)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class in.yourview.yvgpscam.** {
    *** Companion;
}
-keepclasseswithmembers class in.yourview.yvgpscam.** {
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

# Room entities, DAOs, and generated database impl
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Jetpack Credential Manager & Google Identity
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Play Core In-App Updates & Play Services (Maps, Location, Auth, Ads)
-keep class com.google.android.play.core.** { *; }
-keep class com.google.android.gms.ads.** { public *; }
-keep class com.google.ads.** { public *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# OkHttp / Okio / Coroutines
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 Transformer & CameraX
-keep class androidx.media3.** { *; }
-keep class androidx.camera.** { *; }
