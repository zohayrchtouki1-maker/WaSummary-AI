# Room entities and DAOs
-keep class com.wasummary.ai.data.db.** { *; }

# Gson backup & Gemini API models
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.wasummary.ai.backup.** { *; }
-keep class com.wasummary.ai.ai.** { *; }
-keepclassmembers class com.wasummary.ai.backup.** { *; }
-keepclassmembers class com.wasummary.ai.ai.** { *; }

# Notification listener & services
-keep class com.wasummary.ai.service.** { *; }
-keep class com.wasummary.ai.worker.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
