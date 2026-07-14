# SecureVault ProGuard / R8 rules

# Keep Room entities & DAOs (annotation-processed, reflection-sensitive)
-keep class com.securevault.app.data.local.db.entity.** { *; }
-keep interface com.securevault.app.data.local.db.dao.** { *; }

# Hilt
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager

# Kotlin coroutines / serialization internals
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { *; }

# AndroidX Security / Keystore
-keep class androidx.security.crypto.** { *; }

# Do not obfuscate crypto classes — makes security review/audits harder without adding real protection
-keep class com.securevault.app.core.crypto.** { *; }

# Compose
-dontwarn androidx.compose.**

# CameraX
-keep class androidx.camera.** { *; }

# General
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-renamesourcefileattribute SourceFile
