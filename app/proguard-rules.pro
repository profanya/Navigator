# Ktor
-keep class io.ktor.** { *; }
-keep class kotlinx.coroutines.** { *; }

# Сериализация
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.example.navigator.**$$serializer { *; }
-keepclassmembers class org.example.navigator.** {
    *** Companion;
}
-keepclasseswithmembers class org.example.navigator.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# MapLibre
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# Android Auto
-keep class androidx.car.app.** { *; }
-keep class * extends androidx.car.app.CarAppService { *; }
-keep class * extends androidx.car.app.Screen { *; }

# Coil
-keep class coil3.** { *; }
-dontwarn coil3.**

# Общие
-keepattributes Signature
-keepattributes *Annotation*
-keepclassmembers class * extends android.app.Service { public <init>(...); }
-keepclassmembers class * extends androidx.car.app.Screen { public <init>(...); }
