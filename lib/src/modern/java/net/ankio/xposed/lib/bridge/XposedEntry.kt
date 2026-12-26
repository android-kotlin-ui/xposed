/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.ankio.xposed.lib.bridge

import android.app.Application
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import net.ankio.xposed.lib.hook.utils.AppRuntime

/** 新版框架入口，类名写在 `META-INF/xposed/java_init.list` */
abstract class XposedEntry : XposedModule() {

    private lateinit var processName: String

    /** 目标包已加载；系统进程的包名和进程名都是 `android`。热重载时 [application] 是早已创建好的实例 */
    internal abstract fun onLoadPackage(
        packageName: String?,
        processName: String?,
        classLoader: ClassLoader,
        application: Application? = null,
    )

    final override fun onModuleLoaded(param: ModuleLoadedParam) {
        XposedBridge.framework = this
        AppRuntime.modulePath = moduleApplicationInfo.sourceDir
        processName = param.processName
    }

    final override fun onPackageReady(param: PackageReadyParam) =
        onLoadPackage(param.packageName, processName, param.classLoader)

    final override fun onSystemServerStarting(param: SystemServerStartingParam) =
        onLoadPackage("android", "android", param.classLoader)

    /** 模块已更新，本方法在旧代码里执行。只能传系统或目标应用的对象，传模块自己的对象会让旧代码无法回收 */
    final override fun onHotReloading(param: HotReloadingParam): Boolean {
        // 启动到一半不能换：已经在执行的回调不受拆 Hook 影响，会让旧代码继续启动
        if (!AppRuntime.started || !AppRuntime.manifest.onHotReload()) return false
        val manifest = AppRuntime.manifest
        param.setSavedInstanceState(
            arrayOf(
                manifest.packageName,
                manifest.processName.ifEmpty { manifest.packageName },
                AppRuntime.classLoader,
                AppRuntime.application,
            ),
        )
        return true
    }

    /** 在新代码里执行。框架不会重放包加载回调，用旧代码留下的环境重走一遍加载流程 */
    final override fun onHotReloaded(param: HotReloadedParam) {
        onModuleLoaded(param)
        // 先拆后装：反过来会有一段时间新旧两份同时执行，同一笔账单上报两次
        param.oldHookHandles.forEach { it.unhook() }
        val (packageName, processName, classLoader, application) = param.savedInstanceState as Array<*>
        onLoadPackage(
            packageName as String,
            processName as String,
            classLoader as ClassLoader,
            application as Application?,
        )
    }
}
