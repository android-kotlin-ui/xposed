package net.ankio.xposed.gradle

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.gradle.AppPlugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register

class XposedPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.plugins.withType(AppPlugin::class.java) {
            val extension = project.extensions.create("xposed", XposedExtension::class.java, project)

            val generateTask = project.tasks.register<GenerateXposedTask>("generateXposedMetadata") {
                entryClass.set(extension.entryClass)
                moduleDescription.set(extension.moduleDescription)
                minXposedVersion.set(extension.minXposedVersion)
                scopePackages.set(extension.scopePackages)
                generateManifest.set(extension.generateManifest)
                assetsOutputDir.set(project.layout.buildDirectory.dir("generated/xposed/assets"))
                resOutputDir.set(project.layout.buildDirectory.dir("generated/xposed/res"))
                overlayManifest.set(
                    project.layout.buildDirectory.file("generated/xposed/manifest/AndroidManifest.xml"),
                )
            }

            project.tasks.named("preBuild").configure {
                dependsOn(generateTask)
            }

            val generateModernTask = project.tasks.register<GenerateModernXposedTask>("generateModernXposedMetadata") {
                entryClass.set(extension.entryClass)
                moduleDescription.set(extension.moduleDescription)
                scopePackages.set(extension.scopePackages)
                resourcesOutputDir.set(project.layout.buildDirectory.dir("generated/xposed-modern/resources"))
                resOutputDir.set(project.layout.buildDirectory.dir("generated/xposed-modern/res"))
                overlayManifest.set(
                    project.layout.buildDirectory.file("generated/xposed-modern/manifest/AndroidManifest.xml"),
                )
            }

            val androidComponents =
                project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
            androidComponents.onVariants { variant ->
                // 名为 modern 的 flavor 用新版元数据，其余（包括没有 flavor 的工程）都是旧版
                if (variant.productFlavors.any { (_, flavor) -> flavor == "modern" }) {
                    variant.sources.resources?.addGeneratedSourceDirectory(
                        generateModernTask,
                        GenerateModernXposedTask::resourcesOutputDir,
                    )
                    variant.sources.res?.addGeneratedSourceDirectory(
                        generateModernTask,
                        GenerateModernXposedTask::resOutputDir,
                    )
                    if (extension.generateManifest.get()) {
                        variant.sources.manifests.addGeneratedManifestFile(generateModernTask) { task ->
                            task.overlayManifest
                        }
                    }
                    return@onVariants
                }
                variant.sources.assets?.addGeneratedSourceDirectory(
                    generateTask,
                    GenerateXposedTask::assetsOutputDir,
                )
                variant.sources.res?.addGeneratedSourceDirectory(
                    generateTask,
                    GenerateXposedTask::resOutputDir,
                )
                if (extension.generateManifest.get()) {
                    variant.sources.manifests.addGeneratedManifestFile(generateTask) { task ->
                        task.overlayManifest
                    }
                }
            }
        }
    }
}
