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

package net.ankio.xposed.lib.hook.utils

import android.content.Context
import net.ankio.xposed.lib.hook.App

/**
 * 目标应用进程内的轻量键值存储。
 *
 * 基于 [AppRuntime.application] 的 [android.content.SharedPreferences]，
 * 文件名为 [App.TAG]（`HookerEnvironment`），模式为 [Context.MODE_PRIVATE]。
 *
 * 数据按**目标应用包名**隔离（每个被 Hook 的应用各自一份 prefs），用于 Dex 适配缓存、
 * 用户可关闭的 Toast 开关等。系统进程（`packageName == "android"`）或未初始化 Application 时，
 * 读写操作静默跳过。
 */
object DataUtils {

    /**
     * 获取当前目标应用的 [android.content.SharedPreferences] 实例。
     *
     * @return 已就绪时返回 prefs；[AppRuntime.application] 为 `null` 时返回 `null`
     */
    private fun prefs() =
        AppRuntime.application?.getSharedPreferences(App.TAG, Context.MODE_PRIVATE)

    /**
     * 写入字符串配置项。
     *
     * 当 [AppRuntime.manifest.packageName] 为 `"android"` 或 [AppRuntime.application] 为 `null` 时不执行。
     *
     * @param key 配置键
     * @param value 配置值
     */
    fun set(key: String, value: String) {
        if (AppRuntime.manifest.packageName == "android" || AppRuntime.application == null) return
        prefs()?.edit()?.putString(key, value)?.apply()
    }

    /**
     * 读取字符串配置项。
     *
     * 当 [AppRuntime.manifest.packageName] 为 `"android"` 或 [AppRuntime.application] 为 `null` 时返回 [def]。
     *
     * @param key 配置键
     * @param def 键不存在或无法访问 prefs 时的默认值
     * @return 存储的字符串，或 [def]
     */
    fun get(key: String, def: String = ""): String {
        if (AppRuntime.manifest.packageName == "android" || AppRuntime.application == null) return def
        return prefs()?.getString(key, def) ?: def
    }

    /**
     * 读取字符串配置项（语义别名，与 [get] 相同）。
     *
     * @param key 配置键
     * @param def 默认值
     * @return 存储的字符串，或 [def]
     */
    fun configString(key: String, def: String = ""): String = get(key, def)

    /**
     * 读取布尔配置项。
     *
     * 底层仍以字符串形式存于 SharedPreferences：值为 `"true"` / `"false"`（大小写不敏感，见 [String.toBooleanStrict]）。
     * 键不存在或值为空字符串时返回 [def]；无法解析为布尔值时同样返回 [def]。
     *
     * @param key 配置键
     * @param def 键不存在、为空或解析失败时的默认值
     * @return 解析后的布尔值，或 [def]
     */
    fun configBoolean(key: String, def: Boolean = false): Boolean {
        val raw = get(key, "")
        return if (raw.isEmpty()) def else raw.toBooleanStrictOrNull() ?: def
    }
}
