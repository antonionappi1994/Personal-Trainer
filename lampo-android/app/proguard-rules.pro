# PDFBox-Android usa riflessione e risorse caricate per nome
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
# Dipendenze opzionali di jsoup
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
