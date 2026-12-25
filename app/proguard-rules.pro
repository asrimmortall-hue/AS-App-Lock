# Keep Room entities & DAOs
-keep class com.asapplock.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase

# Keep BiometricPrompt and security classes
-keep class androidx.biometric.** { *; }
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }

# Keep Services and Receivers referenced from manifest
-keep class com.asapplock.service.** { *; }
-keep class com.asapplock.ui.lock.LockActivity { *; }
