-dontobfuscate
# https://stackoverflow.com/questions/9651703/using-proguard-with-android-without-obfuscation
-optimizations !code/simplification/arithmetic,!field/*,!class/merging/*,!code/allocation/variable

-keepattributes Signature
-keepattributes Annotation

# JNI and gomobile classes are looked up by name from native code
-keepclasseswithmembers class * { native <methods>; }
-keep class org.torproject.android.service.TProxyService { *; }
-keep class org.torproject.jni.** { *; }
-keep class com.wgtunnel.hevtunnel.** { *; }
-keep class IPtProxy.** { *; }
-keep class go.** { *; }
-keep class net.freehaven.tor.control.** { *; }
