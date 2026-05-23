/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.demo

import android.content.Context
import dalvik.system.DexClassLoader
import net.ankio.xposed.demo.rules.QianjiRules
import net.ankio.xposed.lib.dex.Dex
import net.ankio.xposed.lib.dex.result.ClazzResult
import java.io.File

object DexTestRunner {

    const val ASSET_APK = "qianji_430b2_1096_beta.apk"

    data class Result(
        val found: Map<String, ClazzResult>,
        val missing: List<String>,
    )

    fun prepareApk(context: Context): File {
        val out = File(context.cacheDir, ASSET_APK)
        if (!out.exists()) {
            context.assets.open(ASSET_APK).use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return out
    }

    private fun createClassLoader(context: Context, apk: File): ClassLoader {
        val dexOpt = File(context.codeCacheDir, "dex_opt").apply { mkdirs() }
        return DexClassLoader(
            apk.absolutePath,
            dexOpt.absolutePath,
            null,
            context.classLoader,
        )
    }

    fun run(
        context: Context,
        onProgress: (found: Int, total: Int, ruleName: String) -> Unit,
    ): Result {
        Dex.clearDexCache()
        val apk = prepareApk(context)
        val rules = QianjiRules.all
        val classLoader = createClassLoader(context, apk)
        val found = Dex.findClazz(
            path = apk.absolutePath,
            classLoader = classLoader,
            rules = rules,
            onProgress = onProgress,
        )
        val missing = rules.map { it.name }.filterNot { found.containsKey(it) }
        return Result(found, missing)
    }
}
