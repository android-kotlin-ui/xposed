package net.ankio.xposed.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

abstract class MergeXposedManifestTask : DefaultTask() {

    @get:InputFile
    abstract val mainManifest: RegularFileProperty

    @get:InputFile
    @get:Optional
    abstract val overlayManifest: RegularFileProperty

    @get:Input
    abstract val injectManifest: Property<Boolean>

    @get:OutputFile
    abstract val mergedManifest: RegularFileProperty

    @TaskAction
    fun merge() {
        val main = mainManifest.get().asFile.readText()
        if (!injectManifest.get() || !overlayManifest.isPresent) {
            mergedManifest.get().asFile.writeText(main)
            return
        }
        if (main.contains("xposedmodule")) {
            mergedManifest.get().asFile.writeText(main)
            return
        }
        val overlay = overlayManifest.get().asFile.readText()
        val metaBlock = extractApplicationInner(overlay)
        val merged = if (main.contains("<!-- XPOSED_LIB_META -->")) {
            main.replace(
                Regex("<!-- XPOSED_LIB_META -->[\\s\\S]*?<!-- /XPOSED_LIB_META -->"),
                "<!-- XPOSED_LIB_META -->\n$metaBlock        <!-- /XPOSED_LIB_META -->",
            )
        } else {
            main.replace("</application>", "$metaBlock    </application>")
        }
        mergedManifest.get().asFile.parentFile.mkdirs()
        mergedManifest.get().asFile.writeText(merged)
    }

    private fun extractApplicationInner(manifestXml: String): String {
        val start = manifestXml.indexOf("<application")
        if (start < 0) return ""
        val openEnd = manifestXml.indexOf('>', start)
        val close = manifestXml.indexOf("</application>")
        if (openEnd < 0 || close < 0) return ""
        return manifestXml.substring(openEnd + 1, close)
    }
}
