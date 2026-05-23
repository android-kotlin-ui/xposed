/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.lib.hook.utils

import kotlinx.coroutines.delay
import net.ankio.xposed.lib.dex.Dex
import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.result.ClazzResult
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.hook.ui.AdaptationProgressDialog
import net.ankio.xposed.lib.log.Logger
import net.ankio.xposed.lib.hook.utils.DataUtils.get
import net.ankio.xposed.lib.hook.utils.DataUtils.set
import net.ankio.xposed.lib.hook.utils.MessageUtils.toast

object AdaptationUtils {

    private const val KEY_ADAPT_VERSION = "adaptation_version"
    private const val KEY_RULES_HASH = "adaptation_rules_hash"
    private const val KEY_CLAZZ_JSON = "clazz"

    fun autoAdaption(manifest: HookerManifest): Boolean {
        if (!VersionUtils.check(manifest)) {
            toast("${manifest.appName}版本过低，无法适配，请升级到最新版本后再试。")
            return false
        }
        if (manifest.rules.isEmpty()) return true

        val currentRulesHash = computeRulesHash(manifest.rules)
        val (code, _) = VersionUtils.version()

        val savedVersion = get(KEY_ADAPT_VERSION, "").toLongOrNull() ?: 0L
        val savedRulesHash = get(KEY_RULES_HASH, "")
        Logger.d("savedVersion=$savedVersion, rulesHash=$savedRulesHash")

        if (savedVersion == code && savedRulesHash == currentRulesHash) {
            runCatching {
                manifest.clazz = AdaptationJson.decodeClazzMap(get(KEY_CLAZZ_JSON, ""))
                require(manifest.clazz.size == manifest.rules.size) {
                    "适配失败: 缓存大小不匹配"
                }
                Logger.i("load from cache, clazz ${manifest.clazz}")
                return true
            }.onFailure { e ->
                clearCache()
                Logger.e("cache load failed", e)
            }
        }

        startAdaptationAsync(manifest, manifest.rules, currentRulesHash, code)
        return false
    }

    private fun startAdaptationAsync(
        manifest: HookerManifest,
        rules: MutableList<Clazz>,
        currentRulesHash: String,
        code: Long,
    ) {
        val app = AppRuntime.application
        val progress = AdaptationProgressDialog()
        if (app != null) {
            progress.showWhenActivityReady(app, manifest.appName)
        }

        CoroutineUtils.withIO {
            runCatching {
                val appInfo = AppRuntime.application!!.applicationInfo
                val path = appInfo.sourceDir
                Logger.d("app path=$path")

                val hashMap = Dex.findClazz(
                    path,
                    AppRuntime.application!!.classLoader,
                    rules,
                ) { found, total, ruleName ->
                    progress.updateProgress(found, total, ruleName)
                    Logger.d("progress $found/$total, rule=$ruleName")
                }
                Logger.i("found ${hashMap.size}/${rules.size} rules")
                if (hashMap.size == rules.size) {
                    saveCache(code, currentRulesHash, hashMap)
                    manifest.clazz = hashMap
                    Logger.i("adaptation success, $hashMap")
                    progress.showResult("适配成功，即将重启应用…", dismissAfterMs = 2000L)
                    delay(2000L)
                    app?.let { progress.dismissAndUnregister(it) }
                    AppRuntime.restart()
                } else {
                    Logger.i("adaptation failed, found ${hashMap.size}/${rules.size}")
                    rules.forEach { rule ->
                        if (!hashMap.containsKey(rule.name)) {
                            Logger.i("rule not found: ${rule.name}")
                        }
                    }
                    set(KEY_ADAPT_VERSION, "0")
                    progress.showResult(
                        "适配失败，请检查规则或更新模块。",
                        dismissAfterMs = 3000L,
                    )
                    delay(3000L)
                    app?.let { progress.dismissAndUnregister(it) }
                }
            }.onFailure { e ->
                Logger.e("adaptation error", e)
                progress.showResult(
                    "适配过程发生错误: ${e.message}",
                    dismissAfterMs = 3000L,
                )
                delay(3000L)
                app?.let { progress.dismissAndUnregister(it) }
            }
        }
    }

    private fun computeRulesHash(rules: List<Clazz>): String {
        val fingerprint = rules.joinToString(",") { clazz ->
            "${clazz.name}:${clazz.methods.joinToString("|") { it.toString() }}"
        }
        return fingerprint.hashCode().toString()
    }

    fun clearCache() {
        set(KEY_ADAPT_VERSION, "0")
        set(KEY_RULES_HASH, "")
        set(KEY_CLAZZ_JSON, "")
    }

    private fun saveCache(versionCode: Long, rulesHash: String, map: HashMap<String, ClazzResult>) {
        set(KEY_ADAPT_VERSION, versionCode.toString())
        set(KEY_RULES_HASH, rulesHash)
        set(KEY_CLAZZ_JSON, AdaptationJson.encodeClazzMap(map))
    }
}
