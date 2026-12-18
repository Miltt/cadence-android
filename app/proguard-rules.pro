# ProGuard / R8 rules for Cadence (Play-ready release configuration)

# Preserve readable stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization (Navigation Compose type-safe routes & JSON backup models)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Moshi & Room models
-keep class com.example.data.model.** { *; }
-keep class com.example.data.sync.** { *; }

# Keep AndroidX BiometricPrompt callbacks
-keep class androidx.biometric.** { *; }
