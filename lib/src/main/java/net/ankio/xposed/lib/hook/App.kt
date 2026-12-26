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

import android.app.Application
import android.content.Context
import net.ankio.xposed.lib.bridge.XposedEntry
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.hook.hook.Hooker
import net.ankio.xposed.lib.hook.utils.AdaptationUtils
import net.ankio.xposed.lib.hook.utils.AppRuntime
import net.ankio.xposed.lib.hook.utils.CoroutineUtils
import net.ankio.xposed.lib.hook.utils.MessageUtils
import net.ankio.xposed.lib.log.Logger

/**
 * Xposed 模块入口基类。
 *
 * 宿主在 Gradle `xposed { entryClass(...) }` 中声明 **本类的子类** 作为模块入口。
 * 子类负责配置 Hook 目标、日志、调试开关等。框架回调由 [XposedEntry] 接收：
 * legacy 与 modern 两个版本各有一份实现，本类对两者完全相同。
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
 * 1. [XposedEntry] — 记录模块 APK 路径
 * 2. [onLoadPackage] — 匹配 [hookers]、[setUpLogger]、等待 Application 就绪
 * 3. [onApplicationReady] — 子类的进程级初始化
 * 4. [AdaptationUtils.autoAdaption] — Dex 规则适配（首次可能异步并重启目标应用）
 * 5. [startHooker] — 执行 [HookerManifest.hookLoadPackage] 与各 [PartHooker]
 */
abstract class App : XposedEntry() {

    companion object {
        /** 库内部协程等组件使用的 Logcat 标签 */
        const val TAG = "HookerEnvironment"
    }

    /**
     * 安装日志实现。
     *
     * 在 [onLoadPackage] 命中目标包后、执行 Hook 逻辑前调用，
     * 此时 [AppRuntime.manifest] 与 [AppRuntime.classLoader] 已可用，[AppRuntime.application] 尚未就绪。
     * 默认空实现，使用 [Logger] 内置的 [net.ankio.xposed.lib.log.NoOpLogger]（输出到 `android.util.Log`）。
     * 子类可覆盖并调用 [Logger.install] 注入自定义实现（例如转发到 XposedBridge）。
     */
    open fun setUpLogger() = Unit

    /**
     * 目标应用就绪、Dex 适配开始之前调用一次，在目标应用主线程执行；热重载时在框架的后台线程执行。
     *
     * 用于放开明文流量、初始化 UI 组件等进程级准备工作。
     *
     * @param application 目标 [Application]；系统进程（`android`）为 `null`
     */
    open fun onApplicationReady(application: Application?) = Unit

    /**
     * 需要 Hook 的目标应用清单。
     *
     * 按 [HookerManifest.packageName] 与 [HookerManifest.processName] 与当前加载包匹配；
     * 未命中任一清单时 [onLoadPackage] 直接返回。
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
     * 不会对 [hostApplicationId] 对应包名、系统应用弹出。在后台线程读取，允许做网络或磁盘 IO。
     */
    abstract val showLoadSuccessToast: Boolean

    /**
     * 加载成功 Toast 的文案。
     *
     * 仅当 [showLoadSuccessToast] 为 `true` 且全部 Hook 初始化成功时显示。
     */
    abstract val loadSuccessMessage: String

    /**
     * 本 Xposed 模块的 `applicationId`。
     *
     * 用于跳过对模块自身的 Toast，以及 [AppRuntime.hostApplicationId] 判断。
     */
    abstract val hostApplicationId: String

    /** 新版框架会对同一个包多次回调，重复执行会把每个 Hook 装多份 */
    private var loaded = false

    /**
     * 目标包加载回调（由 [XposedEntry] 转发），每个进程只处理一次。
     *
     * 根据包名/进程名在 [hookers] 中查找目标；匹配后安装日志、挂接 Application、
     * 执行 Dex 适配并启动各 Hooker。
     */
    final override fun onLoadPackage(
        packageName: String?,
        processName: String?,
        classLoader: ClassLoader,
        application: Application?,
    ) {
        val targetApp = findTargetApp(packageName, processName) ?: return
        if (loaded) return
        loaded = true
        AppRuntime.classLoader = classLoader
        AppRuntime.manifest = targetApp
        setUpLogger()
        hookAppContext(targetApp, application) { application ->
            AppRuntime.init(application, application?.classLoader ?: classLoader, targetApp, debug, hostApplicationId)
            Logger.i(
                "Init hook: ${targetApp.packageName}, app path: ${AppRuntime.application?.applicationInfo?.sourceDir}",
            )

            onApplicationReady(application)

            if (!AdaptationUtils.autoAdaption(targetApp)) {
                Logger.w("Auto adaptation failed, ${targetApp.packageName} will not be hooked")
                return@hookAppContext
            }

            startHooker(targetApp)
            AppRuntime.started = true
        }
    }

    /**
     * 在目标应用的 [Application] 就绪（`onCreate` 之后）时执行 [callback]，只执行一次。
     *
     * 系统进程（`packageName == "android"`）没有 Application，热重载时 Application 早已就绪，这两种情况立即执行。
     *
     * 不要改成 Hook `Instrumentation.callApplicationOnCreate`：它只有一行，目标应用用自己的 Instrumentation
     * 子类调它时（如支付宝）会被 dex2oat 内联，Hook 永远不触发也不报错。`attach` 的调用者由框架反优化，不受影响。
     */
    private fun hookAppContext(
        manifest: HookerManifest,
        application: Application?,
        callback: (Application?) -> Unit,
    ) {
        if (manifest.packageName == "android" || application != null) {
            callback(application)
            return
        }
        // 最先开始 attach 的是系统创建的 Application；带壳时它是壳，真正的 Application 由壳在途中自己创建
        var created: Any? = null
        Hooker.onceBefore(Application::class.java, "attach", Context::class.java) { param ->
            created = param.thisObject
            true
        }
        Hooker.onceAfter(Application::class.java, "attach", Context::class.java) { param ->
            if (param.thisObject !== created) return@onceAfter false
            // onCreate 可能声明在父类里
            Hooker.onceAfter(param.thisObject.javaClass.getMethod("onCreate").declaringClass, "onCreate") {
                if (it.thisObject !== created) return@onceAfter false
                // 系统在调它的 onCreate 之前登记 Application，壳最晚在里面换成真正的那个，所以要等它执行完再取
                val application = (created as Application).baseContext.applicationContext as Application
                Logger.d("Hook Application success: ${manifest.packageName} -> ${application.javaClass.name}")
                callback(application)
                true
            }
            true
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
     * 单个失败只记日志，不影响其余 Hook，也不清除适配缓存：规则和 APK 没变，重扫结果必然相同。
     *
     * @param manifest 已适配完成的 Hook 清单
     */
    private fun startHooker(manifest: HookerManifest) {
        var failed = 0
        try {
            manifest.hookLoadPackage()
        } catch (e: Throwable) {
            failed++
            Logger.e(e)
        }

        manifest.partHookers.forEach { hooker ->
            val hookerName = hooker.javaClass.simpleName
            Logger.d("Init part hooker: $hookerName")
            try {
                hooker.hook()
                Logger.d("Part hooker init success: $hookerName")
            } catch (e: Throwable) {
                failed++
                Logger.e("Part hooker error: $hookerName", e)
            }
        }

        if (failed > 0) {
            Logger.w("Hook init finished with $failed failure(s), ${manifest.packageName}")
            return
        }
        Logger.d("Hook init success, ${manifest.packageName}")

        if (
            !manifest.systemApp &&
            manifest.packageName != AppRuntime.hostApplicationId &&
            AppRuntime.hostApplicationId.isNotEmpty()
        ) {
            CoroutineUtils.withIO {
                if (showLoadSuccessToast) MessageUtils.toast(loadSuccessMessage)
            }
        }
    }
}
