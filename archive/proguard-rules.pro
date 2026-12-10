# OkHttp: dependensi opsional (TLS alternatif) yang tidak dipakai di Android.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**

# Jsoup: anotasi dan dependensi opsional.
-dontwarn org.jspecify.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.re2j.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# Jsoup memuat tabel entitas HTML dari resource; jangan buang kelasnya.
-keep class org.jsoup.nodes.Entities { *; }
-keepclassmembers class org.jsoup.nodes.Entities$EscapeMode { *; }
