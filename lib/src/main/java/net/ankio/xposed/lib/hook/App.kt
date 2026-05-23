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

package net.ankio.xposed.lib.hook

import android.app.AndroidAppHelper
import android.app.Application
import android.app.Instrumentation
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.callbacks.XC_LoadPackage
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.hook.hook.Hooker
import net.ankio.xposed.lib.hook.utils.AdaptationUtils
import net.ankio.xposed.lib.hook.utils.AppRuntime
import net.ankio.xposed.lib.hook.utils.CoroutineUtils
import net.ankio.xposed.lib.hook.utils.DataUtils
import net.ankio.xposed.lib.hook.utils.DataUtils.set
import net.ankio.xposed.lib.hook.utils.MessageUtils
import net.ankio.xposed.lib.hook.utils.NetSecurityUtils
import net.ankio.xposed.lib.log.Logger

/**
 * Xposed 模块入口基类。
 *
 * 宿主在 Gradle `xposed { entryClass(...) }` 中声明 **本类的子类** 作为 `assets/xposed_init` 入口。
 * 子类负责配置 Hook 目标、日志、调试开关等；[handleLoadPackage] 与 [initZygote] 为 `final`，请勿覆盖。
 *
 * 典型用法：
 * ```kotlin
 * class MyXposedEntry : App() {
 *     override val hookers = listOf(MyAppHooker())
 *     override val debug = BuildConfig.DEBUG
 *     override val hostApplicationId = BuildConfig.APPLICATION_ID
 * }
 * ```
 *
 * 执行顺序（命中作用域的包进程内）：
 * 1. [initZygote] — 记录模块 APK 路径
 * 2. [handleLoadPackage] — 匹配 [hookers]、[setUpLogger]、等待 Application 就绪
 * 3. [AdaptationUtils.autoAdaption] — Dex 规则适配（首次可能异步并重启目标应用）
 * 4. [startHooker] — 执行 [HookerManifest.hookLoadPackage] 与各 [PartHooker]
 */
abstract class App : IXposedHookLoadPackage, IXposedHookZygoteInit {

    companion object {
        /** 库内部协程等组件使用的 Logcat 标签 */
        const val TAG = "HookerEnvironment"
    }

    /**
     * 安装日志实现。
     *
     * 在 [handleLoadPackage] 命中目标包后、执行 Hook 逻辑前调用。
     * 默认空实现，使用 [Logger] 内置的 [net.ankio.xposed.lib.log.NoOpLogger]（输出到 `android.util.Log`）。
     * 子类可覆盖并调用 [Logger.install] 注入自定义实现（例如转发到 XposedBridge）。
     */
    open fun setUpLogger() = Unit

    /**
     * 需要 Hook 的目标应用清单。
     *
     * 按 [HookerManifest.packageName] 与 [HookerManifest.processName] 与当前加载包匹配；
     * 未命中任一清单时 [handleLoadPackage] 直接返回。
     */
    abstract val hookers: List<HookerManifest>

    /**
     * 是否开启调试模式。
     *
     * 写入 [AppRuntime.debugMode]，供日志实现等读取。
     */
    abstract val debug: Boolean

    /**
     * Hook 初始化成功后，是否在目标应用内弹出 Toast 提示。
     *
     * 不会对 [hostApplicationId] 对应包名、系统应用弹出。
     */
    abstract val showLoadSuccessToast: Boolean

    /**
     * 加载成功 Toast 的文案。
     *
     * 仅当 [showLoadSuccessToast] 为 `true` 且用户未关闭 `load_success` 配置时显示。
     */
    abstract val loadSuccessMessage: String

    /**
     * 本 Xposed 模块的 `applicationId`。
     *
     * 用于跳过对模块自身的 Toast，以及 [AppRuntime.hostApplicationId] 判断。
     */
    abstract val hostApplicationId: String

    /**
     * Zygote 初始化回调（Xposed 框架调用）。
     *
     * 记录模块 APK 路径到 [AppRuntime.modulePath]，供后续加载资源等使用。
     * 子类不可覆盖。
     *
     * @param startupParam Xposed 启动参数，含 `modulePath`；可能为 `null`
     */
    final override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam?) {
        AppRuntime.modulePath = startupParam?.modulePath ?: ""
    }

    /**
     * 目标包加载回调（Xposed 框架调用）。
     *
     * 根据包名/进程名在 [hookers] 中查找目标；匹配后安装日志、挂接 Application、
     * 执行 Dex 适配并启动各 Hooker。子类不可覆盖。
     *
     * @param lpparam 当前被加载应用的包名、进程名、ClassLoader 等
     */
    final override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val targetApp = findTargetApp(lpparam.packageName, lpparam.processName) ?: return
        setUpLogger()
        AppRuntime.classLoader = lpparam.classLoader
        hookAppContext(targetApp) { application ->
            val classLoader = application?.classLoader ?: lpparam.classLoader
            AppRuntime.init(application, classLoader, targetApp, debug, hostApplicationId)
            Logger.i(
                "Init hook: ${AppRuntime.name}, app path: ${AppRuntime.application?.applicationInfo?.sourceDir}",
            )
            NetSecurityUtils.allowCleartextTraffic()

            if (!AdaptationUtils.autoAdaption(targetApp)) {
                Logger.w("Auto adaptation failed, ${AppRuntime.manifest.appName} will not be hooked")
                return@hookAppContext
            }

            startHooker(targetApp)
        }
    }

    /**
     * 在目标进程获得可用的 [Application] 实例后执行 [callback]。
     *
     * - `packageName == "android"`：系统进程，无 Application，直接 `callback(null)`
     * - [HookerManifest.applicationName] 为空：使用 [AndroidAppHelper.currentApplication]
     * - 否则：Hook [Instrumentation.callApplicationOnCreate]，在 `Application.onCreate` 之后回调
     *
     * @param manifest 当前命中的 Hook 清单
     * @param callback 收到 Application 后执行的逻辑；系统 Hook 时参数为 `null`
     */
    private fun hookAppContext(
        manifest: HookerManifest,
        callback: (Application?) -> Unit,
    ) {
        Logger.d("start hook app context")
        when {
            manifest.packageName == "android" -> callback(null)
            manifest.applicationName.isEmpty() -> {
                Logger.d("Using default Application: ${manifest.appName}")
                callback(AndroidAppHelper.currentApplication())
            }
            else -> hookCustomApplication(manifest, callback)
        }
    }

    /** 是否已对自定义 Application 完成一次性 Hook，避免 `onCreate` 重复触发 */
    private var hookedApplication = false

    /**
     * Hook 指定 [HookerManifest.applicationName] 对应 Application 的 `onCreate` 完成时机。
     *
     * 通过 [Instrumentation.callApplicationOnCreate] 后置回调拿到真实 [Application] 实例。
     * Hook 失败时仅打日志，不调用 [callback]。
     *
     * @param manifest 目标清单，提供期望的 Application 类名
     * @param callback Application 就绪后的回调
     */
    private fun hookCustomApplication(
        manifest: HookerManifest,
        callback: (Application?) -> Unit,
    ) {
        try {
            Hooker.after(
                Instrumentation::class.java,
                "callApplicationOnCreate",
                Application::class.java,
            ) { param ->
                if (hookedApplication) return@after
                hookedApplication = true
                val application = param.args[0] as Application
                Logger.d(
                    "Hook Application success: ${manifest.applicationName} -> ${application.javaClass.name}",
                )
                callback(application)
            }
        } catch (e: Throwable) {
            Logger.i("Hook Application failed: ${manifest.applicationName}, error: ${e.message}")
            Logger.e(e)
        }
    }

    /**
     * 根据包名与进程名在 [hookers] 中查找匹配的 [HookerManifest]。
     *
     * @param pkg 当前加载的包名
     * @param processName 当前进程名；为 `null` 时不校验进程名
     * @return 匹配的清单；无匹配时返回 `null`
     */
    private fun findTargetApp(pkg: String?, processName: String?): HookerManifest? {
        if (pkg == null) return null
        for (it in hookers) {
            val process = it.processName.ifEmpty { it.packageName }
            if (it.packageName == pkg) {
                if (processName == null || process == processName) return it
                Logger.d("Process name mismatch: expected $process, got $processName")
            }
        }
        return null
    }

    /**
     * 执行 Hook 初始化：清单级入口、各 [PartHooker]，以及可选的成功 Toast。
     *
     * 先调用 [HookerManifest.hookLoadPackage]，再依次执行 [HookerManifest.partHookers]。
     * 某个 PartHooker 失败时会清除 `adaptation_version` 缓存以便下次重新适配。
     *
     * @param manifest 已适配完成的 Hook 清单
     */
    private fun startHooker(manifest: HookerManifest) {
        try {
            manifest.hookLoadPackage()
        } catch (e: Throwable) {
            Logger.e(e)
        }

        manifest.partHookers.forEach { hooker ->
            val hookerName = hooker.javaClass.simpleName
            Logger.d("Init part hooker: $hookerName")
            try {
                hooker.hook()
                Logger.d("Part hooker init success: $hookerName")
            } catch (e: Throwable) {
                Logger.d("Part hooker error: ${e.message}")
                Logger.e(e)
                set("adaptation_version", "0")
            }
        }

        Logger.d("Hook init success, ${AppRuntime.manifest.appName}")

        if (
            !manifest.systemApp &&
            manifest.packageName != AppRuntime.hostApplicationId &&
            AppRuntime.hostApplicationId.isNotEmpty() &&
            showLoadSuccessToast
        ) {
            CoroutineUtils.withMain {
                MessageUtils.toast(loadSuccessMessage)
            }
        }
    }
}
