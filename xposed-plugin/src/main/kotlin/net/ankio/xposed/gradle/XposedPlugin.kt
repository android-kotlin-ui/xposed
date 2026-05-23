package net.ankio.xposed.gradle

import com.android.build.api.dsl.ApplicationExtension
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
                manifestOutputDir.set(project.layout.buildDirectory.dir("generated/xposed/manifest"))
            }

            val mergedManifestFile =
                project.layout.buildDirectory.file("generated/xposed/merged/AndroidManifest.xml")

            val mergeManifestTask = project.tasks.register<MergeXposedManifestTask>("mergeXposedManifest") {
                dependsOn(generateTask)
                mainManifest.set(project.layout.projectDirectory.file("src/main/AndroidManifest.xml"))
                overlayManifest.set(
                    generateTask.flatMap { task ->
                        task.manifestOutputDir.file("AndroidManifest.xml")
                    },
                )
                injectManifest.set(extension.generateManifest)
                mergedManifest.set(mergedManifestFile)
            }

            project.tasks.named("preBuild").configure {
                dependsOn(generateTask, mergeManifestTask)
            }

            project.afterEvaluate {
                val android = project.extensions.getByType(ApplicationExtension::class.java)
                android.sourceSets.named("main") {
                    manifest.srcFile(mergedManifestFile.get().asFile)
                }
            }

            val androidComponents =
                project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
            androidComponents.onVariants { variant ->
                variant.sources.assets?.addGeneratedSourceDirectory(
                    generateTask,
                    GenerateXposedTask::assetsOutputDir,
                )
                variant.sources.res?.addGeneratedSourceDirectory(
                    generateTask,
                    GenerateXposedTask::resOutputDir,
                )
            }
        }
    }
}
