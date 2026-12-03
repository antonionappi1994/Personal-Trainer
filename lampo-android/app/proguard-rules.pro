# PDFBox-Android usa riflessione e risorse caricate per nome
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
# Dipendenze opzionali di jsoup
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**

# I nomi delle enum sono salvati nelle preferenze, nella libreria e nei backup:
# devono restare uguali tra una versione e l'altra.
-keepclassmembers enum app.lampo.** { <fields>; }
