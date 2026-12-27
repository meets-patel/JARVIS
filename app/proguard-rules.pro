# LiteRT-LM native JNI callbacks and Kotlin API classes
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# Vosk & JNA native bindings
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**

# ML Kit bundled OCR
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# PDFBox Android
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**

# Gson & Room Entities
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class com.meetpatel.jarvis.data.db.** { *; }
-keep class com.meetpatel.jarvis.commands.** { *; }
-keep class com.meetpatel.jarvis.core.** { *; }

# Coroutines & Kotlin reflect
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlin.reflect.**
