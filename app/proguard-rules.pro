# AmiricNG - R8 rules
# Our own classes are used through Gson reflection (settings / servers / subscriptions) and JNI, so keep them as they are.
-keep class com.amiric.vpn.** { *; }
-keep class hev.htproxy.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Gson needs generic signatures and annotations
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class * extends com.google.gson.reflect.TypeToken
-keep class com.google.gson.stream.** { *; }
-dontwarn sun.misc.Unsafe
-dontwarn com.google.errorprone.annotations.**
