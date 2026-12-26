/*
 * Copyright (C) 2025 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-3.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *   limitations under the License.
 */

package net.ankio.xposed.lib.hook.utils

import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.log.Logger

/**
 * 目标应用版本读取与最低版本校验工具。
 *
 * 依赖 [AppRuntime.application] 已初始化（通常在 [net.ankio.xposed.lib.hook.App] 挂接 Application 之后）。
 * 由 [AdaptationUtils] 在 Dex 适配前调用 [check]，版本不满足时中止适配并提示用户升级。
 */
object VersionUtils {

    /**
     * 读取当前目标应用的版本号与版本名。
     *
     * 使用 [AppRuntime.application] 所在包的 [android.content.pm.PackageInfo]：
     * - 版本号：[android.content.pm.PackageInfo.longVersionCode]（API 28+，与 `versionCode` 一致）
     * - 版本名：[android.content.pm.PackageInfo.versionName]
     *
     * @return `Pair<versionCode, versionName>`；[AppRuntime.application] 为 `null` 时返回 `0L to ""`
     */
    fun version(): Pair<Long, String> {
        val app = AppRuntime.application ?: return 0L to ""
        val pm = app.packageManager
        val pi = pm.getPackageInfo(app.packageName, 0)
        val versionName = pi.versionName ?: ""
        val codeLong = pi.longVersionCode
        return codeLong to versionName
    }

    /**
     * 校验目标应用版本是否满足 [HookerManifest.minVersion] 要求。
     *
     * 会先调用 [version] 并打 INFO 日志。当 [HookerManifest.minVersion] 为 `0` 时表示不限制版本，直接返回 `true`；
     * 否则要求当前 `versionCode >= minVersion`。
     *
     * @param manifest 当前命中的 Hook 清单，提供 [HookerManifest.minVersion]
     * @return 版本满足要求为 `true`；低于最低版本为 `false`
     */
    fun check(manifest: HookerManifest): Boolean {
        val (code, name) = version()
        Logger.i("App version: code=$code, name=$name")
        if (manifest.minVersion == 0L) return true
        return code >= manifest.minVersion
    }
}
