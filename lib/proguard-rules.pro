# XposedLib library ProGuard/R8 rules
#
# 用于 lib 模块自身 release 构建（buildTypes.release.isMinifyEnabled = true 时生效）。
# 策略：不对 lib 做任何精简、优化、混淆，完整保留 net.ankio.xposed.lib 包。

# ---------- 全局：本模块不精简、不优化、不混淆 ----------
-dontshrink
-dontoptimize
-dontobfuscate

# ---------- lib 自身：完整保留 ----------
-keep class net.ankio.xposed.lib.** { *; }
-keep interface net.ankio.xposed.lib.** { *; }
-keep enum net.ankio.xposed.lib.** { *; }

# Kotlin 元数据与反射
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod,Exceptions,*Annotation*

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class net.ankio.xposed.lib.**$$serializer { *; }
-keepclassmembers class net.ankio.xposed.lib.** {
    *** Companion;
}
-keepclasseswithmembers class net.ankio.xposed.lib.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# dexlib2
-keep class org.jf.dexlib2.** { *; }
-keep interface org.jf.dexlib2.** { *; }

# Xposed（compileOnly，运行时由框架提供）
-dontwarn de.robv.android.xposed.**
-dontwarn io.github.libxposed.**

# 调试堆栈可读性（可选，便于 release 包定位问题）
-keepattributes SourceFile,LineNumberTable
