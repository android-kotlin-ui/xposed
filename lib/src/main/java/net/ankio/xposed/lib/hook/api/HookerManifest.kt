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

package net.ankio.xposed.lib.hook.api

import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.result.ClazzResult

/**
 * 单个 Hook 目标的配置清单（抽象基类）。
 *
 * 每个目标应用（包名/进程）对应一个 [HookerManifest] 子类，声明在 [net.ankio.xposed.lib.hook.App.hookers] 中。
 * 框架负责版本校验、Dex 适配、按序执行 [hookLoadPackage] 与 [partHookers]。
 */
abstract class HookerManifest {

    /** 目标应用包名，用于与 Xposed `loadPackage` 参数匹配 */
    abstract val packageName: String

    /**
     * 目标进程名。
     *
     * 为空时默认与 [packageName] 相同；多进程应用可指定具体进程名以缩小 Hook 范围。
     */
    open var processName: String = ""

    /** 应用显示名，用于日志、Toast、适配弹窗标题 */
    abstract val appName: String

    /**
     * 包级 Hook 入口。
     *
     * 在 Dex 适配完成、各 [PartHooker] 执行之前调用，适合注册与 Application 无关的全局 Hook。
     */
    abstract fun hookLoadPackage()

    /**
     * 模块更新后，能否不重启目标进程直接换上新代码（仅 modern，legacy 不会调用）。
     *
     * 在旧代码里执行。返回 `true` 前要注销广播接收器、停掉自己的线程、移除加到目标应用里的 View；
     * 随后框架拆掉全部旧 Hook，新代码重新执行 [hookLoadPackage] 和 [partHookers]。
     * 依赖应用启动阶段才能拿到的对象时不要返回 `true`：新代码拿不到它们。
     *
     * 默认 `false`：继续运行旧代码，直到目标进程重启。
     */
    open fun onHotReload(): Boolean = false

    /** 是否为系统应用；为 `true` 时不弹出加载成功 Toast */
    open val systemApp: Boolean = false

    /**
     * 功能级 Hook 列表。
     *
     * 每个 [PartHooker] 独立 [PartHooker.hook]，某一失败不影响其余 Hooker 尝试执行。
     */
    abstract var partHookers: MutableList<PartHooker>

    /**
     * Dex 类/方法定位规则列表。
     *
     * 由 [net.ankio.xposed.lib.hook.utils.AdaptationUtils] 扫描 APK 填充 [clazz]；
     * 为空则跳过适配。
     */
    abstract var rules: MutableList<Clazz>

    /**
     * 最低支持的 target 应用 versionCode（`longVersionCode`）。
     *
     * `0` 表示不限制版本。
     */
    open var minVersion: Long = 0

    /**
     * 需要附加授予的运行时权限列表（预留扩展）。
     */
    open var permissions: MutableList<String> = mutableListOf()

    /**
     * 目标 Application 全限定类名。
     *
     * 不再起作用：框架统一在 `Instrumentation.callApplicationOnCreate` 之后取得 Application。保留字段只为源码兼容。
     */
    open var applicationName: String = "android.app.Application"

    /**
     * Dex 适配成功后的类/方法映射。
     *
     * 键为 [Clazz.name]（规则标识），值为运行时实际类名与方法名；由框架写入，Hook 代码通过 [HookerClazz] 读取。
     */
    open var clazz = HashMap<String, ClazzResult>()
}
