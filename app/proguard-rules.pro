# Keep Kotlinx Serialization generated classes and Navigation 3 NavKeys
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ywhdr.lanreader.**$$serializer { *; }
-keepclassmembers class com.ywhdr.lanreader.** {
    *** Companion;
}
-keepclasseswithmembers class com.ywhdr.lanreader.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.ywhdr.lanreader.HomeKey { *; }
-keep class com.ywhdr.lanreader.DetailKey { *; }
-keep class com.ywhdr.lanreader.ReaderKey { *; }
-keep class com.ywhdr.lanreader.core.model.** { *; }
-keep class com.ywhdr.lanreader.core.network.**Dto { *; }
-keep class com.ywhdr.lanreader.core.update.**Dto { *; }

# OkHttp / platform optional classes
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**
