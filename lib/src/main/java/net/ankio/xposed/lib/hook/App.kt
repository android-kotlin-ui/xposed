/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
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
 * Xposed 框架入口基类。
 *
 * 宿主在 `xposed { entryClass(...) }` 中声明 **本类的子类** 作为 `xposed_init` 入口，例如：
 * ```kotlin
 * class MyXposedEntry : App()
 * ```
 *
 */
abstract class App : IXposedHookLoadPackage, IXposedHookZygoteInit {

    companion object {
        const val TAG = "HookerEnvironment"
    }


    abstract fun setUpLogger()

    abstract val hookers: List<HookerManifest>

    abstract val debug: Boolean

    abstract val showLoadSuccessToast: Boolean

    abstract val loadSuccessMessage: String

    abstract val hostApplicationId: String

    final override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam?) {
        AppRuntime.modulePath = startupParam?.modulePath ?: ""
    }

    final override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val targetApp = findTargetApp(lpparam.packageName, lpparam.processName) ?: return
        setUpLogger()
        AppRuntime.classLoader = lpparam.classLoader
        hookAppContext(targetApp) { application ->
            val classLoader = application?.classLoader ?: lpparam.classLoader
            AppRuntime.init(application, classLoader, targetApp,debug,hostApplicationId)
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

    private var hookedApplication = false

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
                if (DataUtils.configBoolean("load_success", true)) {
                    MessageUtils.toast(loadSuccessMessage)
                }
            }
        }
    }
}
