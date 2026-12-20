-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class ua.play.tv.**$$serializer { *; }
-keepclassmembers class ua.play.tv.** { *** Companion; }
-keepclasseswithmembers class ua.play.tv.** { kotlinx.serialization.KSerializer serializer(...); }

# Retrofit інтерфейси
-keep,allowobfuscation interface ua.play.tv.data.tmdb.TmdbApi
