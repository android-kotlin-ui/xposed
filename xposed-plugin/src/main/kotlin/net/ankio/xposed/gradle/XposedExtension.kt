package net.ankio.xposed.gradle

import org.gradle.api.Project
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

abstract class XposedExtension(project: Project) {

    /** 模块入口类，必须继承 [net.ankio.xposed.lib.hook.App] */
    val entryClass: Property<String> = project.objects.property(String::class.java).convention("")

    val moduleDescription: Property<String> = project.objects.property(String::class.java).convention("")

    /** 仅旧版使用；新版固定为 API 101 起 */
    val minXposedVersion: Property<Int> = project.objects.property(Int::class.java).convention(93)

    val scopePackages: ListProperty<String> = project.objects.listProperty(String::class.java)

    val generateManifest: Property<Boolean> = project.objects.property(Boolean::class.java).convention(true)

    /** 作用域包名；系统进程写 `android`，新版会自动换成 `system` */
    fun scope(vararg packages: String) {
        scopePackages.addAll(packages.toList())
    }
}
