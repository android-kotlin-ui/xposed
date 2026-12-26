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

abstract class GenerateXposedTask : DefaultTask() {

    @get:Input
    abstract val entryClass: Property<String>

    @get:Input
    abstract val moduleDescription: Property<String>

    @get:Input
    abstract val minXposedVersion: Property<Int>

    @get:Input
    abstract val scopePackages: ListProperty<String>

    @get:Input
    abstract val generateManifest: Property<Boolean>

    @get:OutputDirectory
    abstract val assetsOutputDir: DirectoryProperty

    @get:OutputDirectory
    abstract val resOutputDir: DirectoryProperty

    @get:OutputFile
    abstract val overlayManifest: RegularFileProperty

    @TaskAction
    fun generate() {
        val assetsDir = assetsOutputDir.get().asFile.apply { mkdirs() }
        val entryClassName = entryClass.get().trim()
        require(entryClassName.isNotEmpty()) {
            "请配置 xposed.entryClass.set(\"你的包名.XxxEntry\")，且该类必须继承 net.ankio.xposed.lib.hook.App"
        }
        File(assetsDir, "xposed_init").writeText("$entryClassName\n")

        val valuesDir = File(resOutputDir.get().asFile, "values").apply { mkdirs() }
        // 系统进程的作用域名：旧版 LSPosed 是 android，Vector 2.2 是 system，两个都写
        val scopes = scopePackages.get().filter { it.isNotBlank() }
            .flatMap { if (it == "android") listOf("android", "system") else listOf(it) }.distinct()
        val scopeXml = buildString {
            appendLine("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            appendLine("<resources>")
            appendLine("    <string-array name=\"xposed_scope\" translatable=\"false\">")
            scopes.forEach { pkg ->
                appendLine("        <item>$pkg</item>")
            }
            appendLine("    </string-array>")
            appendLine("</resources>")
        }
        File(valuesDir, "xposed_generated.xml").writeText(scopeXml)

        if (generateManifest.get()) {
            val desc = escapeXmlAttribute(moduleDescription.get())
            val manifestXml = """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application>
                        <meta-data android:name="xposedmodule" android:value="true" />
                        <meta-data android:name="xposeddescription" android:value="$desc" />
                        <meta-data android:name="xposedminversion" android:value="${minXposedVersion.get()}" />
                        <meta-data android:name="xposedscope" android:resource="@array/xposed_scope" />
                    </application>
                </manifest>
            """.trimIndent() + "\n"
            val manifestFile = overlayManifest.get().asFile
            manifestFile.parentFile.mkdirs()
            manifestFile.writeText(manifestXml)
        }
    }

    private fun escapeXmlAttribute(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
