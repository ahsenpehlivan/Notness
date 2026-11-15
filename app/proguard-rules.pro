# Keep Line Numbers & Source File for readable crash stack traces in Google Play Console
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization safe rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep all @Serializable classes and their generated serializers
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepnames class <2>$<3>

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$* {
    kotlinx.serialization.KSerializer serializer(...);
}

-keepclassmembers class **$$serializer {
    *;
}

# Keep Notness data models & repository serialization models intact
-keep class com.notness.data.model.** { *; }
-keep class com.notness.data.repository.AccountUser { *; }
-keep class com.notness.data.repository.AccountUser$* { *; }
-keep class com.notness.data.repository.SupabaseTabletFolder { *; }
-keep class com.notness.data.repository.SupabaseTabletFolder$* { *; }
-keep class com.notness.data.repository.SupabaseTabletDoc { *; }
-keep class com.notness.data.repository.SupabaseTabletDoc$* { *; }
-keep class com.notness.data.repository.SupabaseTabletAnnotation { *; }
-keep class com.notness.data.repository.SupabaseTabletAnnotation$* { *; }
-keep class com.notness.data.repository.LibraryMetadata { *; }
-keep class com.notness.data.repository.LibraryMetadata$* { *; }

# Keep Supabase & Ktor runtime reflection classes safe
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.coroutines.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.slf4j.**

# PDFBox-Android (uses reflection for PDF filters, fonts, and security handlers)
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
