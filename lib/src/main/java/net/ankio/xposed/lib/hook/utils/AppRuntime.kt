/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.lib.hook.utils

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.os.Process
import de.robv.android.xposed.XposedHelpers
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.log.Logger

object AppRuntime {

    /** 调试模式，由宿主在 [init] 时设置 */
    var debugMode: Boolean = false

    fun isDebugMode(): Boolean = debugMode

    var application: Application? = null
    lateinit var classLoader: ClassLoader
    var modulePath: String = ""
    var moduleSoPath: String = ""
    var name: String = ""
    lateinit var manifest: HookerManifest

    /** 宿主模块 applicationId，用于判断是否跳过对自身模块的提示 */
    var hostApplicationId: String = ""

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

    fun attachResource(context: Context) {
        XposedHelpers.callMethod(
            context.resources.assets,
            "addAssetPath",
            modulePath,
        )
    }

    fun restart() {
        val app = application ?: return
        val intent = app.packageManager.getLaunchIntentForPackage(app.packageName)
        intent?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_NEW_TASK)
        if (intent != null) app.startActivity(intent)
        Process.killProcess(Process.myPid())
    }

    @SuppressLint("UnsafeDynamicallyLoadedCode")
    fun load(name: String) {
        try {
            val file = moduleSoPath + "lib$name.so"
            System.load(file)
            Logger.d("Load $name success")
        } catch (e: Throwable) {
            Logger.e("Load $name failed : $e", e)
        }
    }
}
