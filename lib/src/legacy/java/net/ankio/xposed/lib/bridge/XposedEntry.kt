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
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.callbacks.XC_LoadPackage
import net.ankio.xposed.lib.hook.utils.AppRuntime

/** 旧版框架入口，类名写在 `assets/xposed_init` */
abstract class XposedEntry : IXposedHookLoadPackage, IXposedHookZygoteInit {

    /** 目标包已加载；系统进程的包名和进程名都是 `android`。[application] 只在 modern 热重载时有值 */
    internal abstract fun onLoadPackage(
        packageName: String?,
        processName: String?,
        classLoader: ClassLoader,
        application: Application? = null,
    )

    final override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam?) {
        AppRuntime.modulePath = startupParam?.modulePath ?: ""
    }

    final override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) =
        onLoadPackage(lpparam.packageName, lpparam.processName, lpparam.classLoader)
}
