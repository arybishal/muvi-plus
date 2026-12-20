# MUVI Plus R8 keep rules.
# libVLC: JNI callbacks and native-registered classes must keep their names.
-keep class org.videolan.libvlc.** { *; }
-keepclassmembers class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**
# yt-dlp / FFmpeg / aria2c Android bundles: reflection + native entry points.
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
# JSch / jcifs-ng / commons-net (network shares) use reflection heavily.
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-keep class jcifs.** { *; }
-dontwarn jcifs.**
-keep class org.apache.commons.net.** { *; }
-dontwarn org.apache.commons.net.**
# OkHttp / Coil are R8-safe via consumer rules; keep signatures for safety.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.slf4j.impl.StaticLoggerBinder
-dontwarn org.slf4j.**
