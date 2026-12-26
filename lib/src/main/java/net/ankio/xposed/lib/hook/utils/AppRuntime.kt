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

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.os.Process
import net.ankio.xposed.lib.bridge.XposedHelpers
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.log.Logger

/**
 * 目标应用进程内的 Hook 运行时上下文（单例）。
 *
 * 在 [net.ankio.xposed.lib.hook.App.handleLoadPackage] 命中作用域后，由框架写入当前进程的
 * Application、ClassLoader、模块路径与命中的 [HookerManifest] 等信息；库内各组件（[Hooker]、
 * [DataUtils]、[VersionUtils]、[AdaptationUtils] 等）通过本对象读取环境，避免层层传参。
 *
 * **注意**：状态按进程隔离；Zygote 阶段仅设置 [modulePath]，完整 [init] 在 Application 就绪后执行。
 */
object AppRuntime {

    /**
     * 是否开启调试模式。
     *
     * 由 [net.ankio.xposed.lib.hook.App.debug] 在 [init] 时写入，供日志等组件读取。
     */
    var debugMode: Boolean = false

    /**
     * 当前是否为调试模式。
     *
     * @return [debugMode] 的值
     */
    fun isDebugMode(): Boolean = debugMode

    /**
     * 目标应用的 [Application] 实例。
     *
     * 系统 Hook（`packageName == "android"`）或未挂接到 Application 时为 `null`。
     */
    var application: Application? = null

    /**
     * 目标进程用于加载 Hook 类的 [ClassLoader]。
     *
     * 优先为 [application] 的 ClassLoader；Application 不可用时为 Xposed 传入的 `lpparam.classLoader`。
     */
    lateinit var classLoader: ClassLoader

    /**
     * 本 Xposed 模块 APK 在磁盘上的路径。
     *
     * 在 [net.ankio.xposed.lib.hook.App.initZygote] 中由 `startupParam.modulePath` 赋值，
     * 供 [attachResource] 向目标应用注入模块 assets。
     */
    var modulePath: String = ""

    /**
     * 模块 native 库所在目录前缀（以 `/` 结尾的路径）。
     *
     * 与 [load] 拼接为 `lib{name}.so` 的完整路径；未配置时为空字符串。
     */
    var moduleSoPath: String = ""

    /**
     * 当前命中目标的显示名称。
     *
     * 等于 [manifest.appName]，便于日志输出。
     */
    var name: String = ""

    /**
     * 当前命中的 [HookerManifest]。
     *
     * 命中作用域时赋值，早于 [net.ankio.xposed.lib.hook.App.setUpLogger]；Dex 适配成功后 [HookerManifest.clazz] 会被填充。
     */
    lateinit var manifest: HookerManifest

    /** 命中了目标且 Hook 已全部启动。未命中的子进程、正在适配或启动的进程都是 `false` */
    @Volatile
    internal var started = false

    /**
     * 本 Xposed 模块的 `applicationId`。
     *
     * 用于跳过对模块自身进程的 Toast 等提示（见 [net.ankio.xposed.lib.hook.App.startHooker]）。
     */
    var hostApplicationId: String = ""

    /**
     * 初始化当前进程的 Hook 运行时状态。
     *
     * 在目标 Application 就绪后由 [net.ankio.xposed.lib.hook.App] 调用一次。
     *
     * @param app 目标 [Application]；系统 Hook 等场景可为 `null`
     * @param loader Xposed 提供的包 ClassLoader，[app] 为 `null` 时使用
     * @param m 命中的 Hook 清单
     * @param debug 是否调试模式，写入 [debugMode]
     * @param hostAppId 模块 applicationId，写入 [hostApplicationId]
     */
    fun init(
        app: Application?,
        loader: ClassLoader,
        m: HookerManifest,
        debug: Boolean = false,
        hostAppId: String = "",
    ) {
        application = app
        classLoader = app?.classLoader ?: loader
        manifest = m
        name = m.appName
        debugMode = debug
        hostApplicationId = hostAppId
    }

    /**
     * 将模块 APK 的 assets 挂载到 [context] 的资源管理器。
     *
     * 通过反射调用 `AssetManager.addAssetPath(modulePath)`，使目标进程可访问模块内资源。
     *
     * @param context 需要附加资源的 Context（通常为 Activity 或 Application）
     */
    fun attachResource(context: Context) {
        XposedHelpers.callMethod(
            context.resources.assets,
            "addAssetPath",
            modulePath,
        )
    }

    /**
     * 重启当前目标应用进程。
     *
     * 启动目标包的主 Activity（`FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_NEW_TASK`），
     * 随后 [Process.killProcess] 结束当前进程。常用于 Dex 适配成功后让 Hook 在新进程中生效。
     *
     * [application] 为 `null` 时不执行任何操作。
     */
    fun restart() {
        val app = application ?: return
        val intent = app.packageManager.getLaunchIntentForPackage(app.packageName)
        intent?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_NEW_TASK)
        if (intent != null) app.startActivity(intent)
        Process.killProcess(Process.myPid())
    }

    /**
     * 从 [moduleSoPath] 动态加载 native 库。
     *
     * 加载路径为 `{moduleSoPath}lib{name}.so`。失败时打 ERROR 日志，不抛出异常。
     *
     * @param name 库名（不含 `lib` 前缀与 `.so` 后缀），例如 `"hook"` 对应 `libhook.so`
     */
    @SuppressLint("UnsafeDynamicallyLoadedCode")
    fun load(name: String) {
        try {
            val file = moduleSoPath + "lib$name.so"
            System.load(file)
            Logger.d("Load $name success")
        } catch (e: Throwable) {
            Logger.e("Load $name failed: $e", e)
        }
    }
}
