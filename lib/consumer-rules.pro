# XposedLib consumer ProGuard/R8 rules
#
# 本文件会随 AAR 传递给依赖方（如 app 模块）。
# 当宿主开启 release 混淆/精简时，确保 lib 包内代码不被删除、不被重命名。

# ---------- lib 自身：完整保留，不精简、不混淆 ----------
-keep class net.ankio.xposed.lib.** { *; }
-keep interface net.ankio.xposed.lib.** { *; }
-keep enum net.ankio.xposed.lib.** { *; }

# 模块入口类只被 assets/xposed_init 或 META-INF/xposed/java_init.list 以字符串引用，R8 看不到，不保留会被整个删除
-keep class * extends net.ankio.xposed.lib.hook.App { <init>(); }

# Kotlin 元数据与反射（Hooker、序列化、伴生对象等）
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod,Exceptions,*Annotation*

# kotlinx.serialization（AdaptationJson / ClazzResult / MethodResult）
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class net.ankio.xposed.lib.**$$serializer { *; }
-keepclassmembers class net.ankio.xposed.lib.** {
    *** Companion;
}
-keepclasseswithmembers class net.ankio.xposed.lib.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# dexlib2（lib 以 implementation 打包，Dex 扫描依赖完整类结构）
-keep class org.jf.dexlib2.** { *; }
-keep interface org.jf.dexlib2.** { *; }

# Xposed API 由宿主 compileOnly 提供，仅保留 lib 中对 Xposed 的引用签名
-dontwarn de.robv.android.xposed.**
-dontwarn io.github.libxposed.**
