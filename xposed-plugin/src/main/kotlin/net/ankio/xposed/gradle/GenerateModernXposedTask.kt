package net.ankio.xposed.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.io.File

/** 生成新版（libxposed）模块元数据：`META-INF/xposed` 下的三个文件和模块描述 */
abstract class GenerateModernXposedTask : DefaultTask() {

    @get:Input
    abstract val entryClass: Property<String>

    @get:Input
    abstract val moduleDescription: Property<String>

    @get:Input
    abstract val scopePackages: ListProperty<String>

    @get:OutputDirectory
    abstract val resourcesOutputDir: DirectoryProperty

    @get:OutputDirectory
    abstract val resOutputDir: DirectoryProperty

    @get:OutputFile
    abstract val overlayManifest: RegularFileProperty

    @TaskAction
    fun generate() {
        val entryClassName = entryClass.get().trim()
        require(entryClassName.isNotEmpty()) {
            "请配置 xposed.entryClass.set(\"你的包名.XxxEntry\")，且该类必须继承 net.ankio.xposed.lib.hook.App"
        }
        val metaDir = File(resourcesOutputDir.get().asFile, "META-INF/xposed").apply { mkdirs() }
        File(metaDir, "java_init.list").writeText("$entryClassName\n")
        // 是否接受热重载由 HookerManifest.onHotReload 决定
        File(metaDir, "module.prop").writeText("minApiVersion=102\ntargetApiVersion=102\nautoHotReload=true\n")
        // 新版用虚拟包名 system 表示系统进程，android 只对应它的 :ui 进程
        val scopes = scopePackages.get().filter { it.isNotBlank() }.map { if (it == "android") "system" else it }
        File(metaDir, "scope.list").writeText(scopes.distinct().joinToString("\n", postfix = "\n"))

        // android:description 只接受资源引用
        val valuesDir = File(resOutputDir.get().asFile, "values").apply { mkdirs() }
        File(valuesDir, "xposed_generated.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="xposed_module_description" translatable="false">${escape(moduleDescription.get())}</string>
            </resources>
            """.trimIndent() + "\n",
        )
        overlayManifest.get().asFile.apply { parentFile.mkdirs() }.writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:description="@string/xposed_module_description" />
            </manifest>
            """.trimIndent() + "\n",
        )
    }

    private fun escape(value: String) = value
        .replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"")
        .replace("&", "&amp;").replace("<", "&lt;")
}
