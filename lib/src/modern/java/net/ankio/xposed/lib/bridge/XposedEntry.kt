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

import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import net.ankio.xposed.lib.hook.utils.AppRuntime

/** 新版框架入口，类名写在 `META-INF/xposed/java_init.list` */
abstract class XposedEntry : XposedModule() {

    private lateinit var processName: String

    /** 目标包已加载；系统进程的包名和进程名都是 `android` */
    internal abstract fun onLoadPackage(packageName: String?, processName: String?, classLoader: ClassLoader)

    final override fun onModuleLoaded(param: ModuleLoadedParam) {
        XposedBridge.framework = this
        AppRuntime.modulePath = moduleApplicationInfo.sourceDir
        processName = param.processName
    }

    final override fun onPackageReady(param: PackageReadyParam) =
        onLoadPackage(param.packageName, processName, param.classLoader)

    final override fun onSystemServerStarting(param: SystemServerStartingParam) =
        onLoadPackage("android", "android", param.classLoader)
}
