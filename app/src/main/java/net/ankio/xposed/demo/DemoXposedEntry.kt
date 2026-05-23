/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.demo

import android.util.Log
import de.robv.android.xposed.XposedBridge
import net.ankio.xposed.demo.xposed.QianJi
import net.ankio.xposed.lib.hook.App
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.log.Logger

/**
 * Xposed 入口：继承 [App]，在 `xposed_init` 中加载。
 */
class DemoXposedEntry : App() {

    override val hookers: List<HookerManifest> = listOf(
        QianJi()
    )

    override val debug: Boolean = BuildConfig.DEBUG

    override val showLoadSuccessToast: Boolean = true

    override val loadSuccessMessage: String = "XposedLib 演示模块已加载"

    override val hostApplicationId: String = BuildConfig.APPLICATION_ID

}
