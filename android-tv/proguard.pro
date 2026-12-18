# Nur Verkleinern (ExoPlayer/Guava), nichts umbenennen oder umbauen
-dontobfuscate
-dontoptimize
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
# Eigener Code und JSch (lädt Verfahren per Class.forName) vollständig behalten
-keep class de.mediathek.rekorder.** { *; }
-keep class com.jcraft.jsch.** { *; }
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
# Optionale Abhängigkeiten, die es auf Android nicht gibt
-dontwarn com.jcraft.jsch.**
-dontwarn org.apache.logging.**
-dontwarn org.slf4j.**
-dontwarn org.bouncycastle.**
-dontwarn org.newsclub.**
-dontwarn com.sun.jna.**
-dontwarn org.ietf.jgss.**
-dontwarn androidx.**.R
-dontwarn androidx.**.R$*
# FFmpeg-Ton (MP2, AC-3 …): DefaultRenderersFactory lädt den Renderer per Reflexion
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-dontwarn kotlin.**
-dontwarn com.google.errorprone.annotations.**
