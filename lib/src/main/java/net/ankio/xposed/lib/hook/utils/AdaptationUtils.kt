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

/**
 * Dex 规则自动适配与缓存管理。
 *
 * 在 Hook 启动前扫描目标 APK，按 [HookerManifest.rules] 定位混淆类/方法，
 * 结果写入 [HookerManifest.clazz] 并持久化到 [DataUtils]（SharedPreferences）。
 * 应用版本或规则变更时自动失效缓存并重新适配。
 */
object AdaptationUtils {

    /** 缓存键：上次适配成功时的目标应用 versionCode */
    private const val KEY_ADAPT_VERSION = "adaptation_version"

    /** 缓存键：规则列表指纹，用于检测规则是否变更 */
    private const val KEY_RULES_HASH = "adaptation_rules_hash"

    /** 缓存键：适配结果 JSON（[AdaptationJson] 序列化的 [ClazzResult] 映射） */
    private const val KEY_CLAZZ_JSON = "clazz"

    /**
     * 对 [manifest] 执行自动适配（同步入口）。
     *
     * 1. [VersionUtils.check] 校验最低版本
     * 2. 无规则时直接返回 `true`
     * 3. 版本号 + 规则指纹命中缓存时，从 [DataUtils] 恢复 [HookerManifest.clazz]
     * 4. 否则在 IO 协程中异步扫描 APK，显示 [AdaptationProgressDialog]，成功后 [AppRuntime.restart]
     *
     * @param manifest 当前命中的 Hook 清单
     * @return `true` 表示已就绪可继续 Hook；`false` 表示正在异步适配或版本/缓存失败，调用方应中止 Hook
     */
    fun autoAdaption(manifest: HookerManifest): Boolean {
        if (!VersionUtils.check(manifest)) {
            toast("${manifest.appName}版本过低，无法适配，请升级到最新版本后再试。")
            return false
        }
        if (manifest.rules.isEmpty()) return true

        val apkPath = AppRuntime.application!!.applicationInfo.sourceDir
        val currentRulesHash = computeRulesHash(manifest.rules, apkPath)
        val (code, _) = VersionUtils.version()

        val savedVersion = get(KEY_ADAPT_VERSION, "").toLongOrNull() ?: 0L
        val savedRulesHash = get(KEY_RULES_HASH, "")
        Logger.d("Adaptation cache: savedVersion=$savedVersion, rulesHash=$savedRulesHash")

        if (savedVersion == code && savedRulesHash == currentRulesHash) {
            runCatching {
                manifest.clazz = AdaptationJson.decodeClazzMap(get(KEY_CLAZZ_JSON, ""))
                require(manifest.clazz.size == manifest.rules.size) {
                    "适配失败: 缓存大小不匹配"
                }
                Logger.i("Adaptation loaded from cache: ${manifest.clazz}")
                return true
            }.onFailure { e ->
                clearCache()
                Logger.e("Failed to load adaptation cache", e)
            }
        }

        startAdaptationAsync(manifest, manifest.rules, currentRulesHash, code, apkPath)
        return false
    }

    /**
     * 在后台线程执行 Dex 扫描并更新 UI 进度弹窗。
     *
     * @param manifest 目标清单，成功后写入 [HookerManifest.clazz]
     * @param rules 待匹配的规则列表
     * @param currentRulesHash 当前规则指纹
     * @param code 当前目标应用 versionCode
     * @param apkPath 目标应用 APK 路径
     */
    private fun startAdaptationAsync(
        manifest: HookerManifest,
        rules: MutableList<Clazz>,
        currentRulesHash: String,
        code: Long,
        apkPath: String,
    ) {
        val app = AppRuntime.application
        val progress = AdaptationProgressDialog()
        if (app != null) {
            progress.showWhenActivityReady(app, manifest.appName)
        }

        CoroutineUtils.withIO {
            runCatching {
                Logger.d("App path: $apkPath")

                val hashMap = Dex.findClazz(
                    apkPath,
                    AppRuntime.application!!.classLoader,
                    rules,
                ) { found, total, ruleName ->
                    progress.updateProgress(found, total, ruleName)
                    Logger.d("Adaptation progress: $found/$total, rule=$ruleName")
                }
                Logger.i("Adaptation found ${hashMap.size}/${rules.size} rules")
                if (hashMap.size == rules.size) {
                    saveCache(code, currentRulesHash, hashMap)
                    manifest.clazz = hashMap
                    Logger.i("Adaptation success: $hashMap")
                    progress.showResult("适配成功，即将重启应用…", dismissAfterMs = 2000L)
                    delay(2000L)
                    app?.let { progress.dismissAndUnregister(it) }
                    AppRuntime.restart()
                } else {
                    Logger.i("Adaptation failed, found ${hashMap.size}/${rules.size}")
                    rules.forEach { rule ->
                        if (!hashMap.containsKey(rule.name)) {
                            Logger.i("Rule not found: ${rule.name}")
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
                Logger.e("Adaptation error", e)
                progress.showResult(
                    "适配过程发生错误: ${e.message}",
                    dismissAfterMs = 3000L,
                )
                delay(3000L)
                app?.let { progress.dismissAndUnregister(it) }
            }
            // 每个进程只适配一次，失败时不重启，不能把整个 APK 的 dex 留在目标应用内存里
            Dex.clearDexCache()
        }
    }

    /**
     * 适配结果由「规则全部内容 + 目标 APK」唯一决定，二者任一变化都必须重新适配。
     *
     * 安装路径在每次安装时都会变，用来识别版本号相同但内容不同的包（如测试版）。
     */
    internal fun computeRulesHash(rules: List<Clazz>, apkPath: String): String =
        "$apkPath|${rules.joinToString(",")}".hashCode().toString()

    /**
     * 清除本地适配缓存（版本、规则指纹、类映射 JSON）。
     *
     * 缓存损坏时自动调用，也可手动调用以强制重新适配。
     */
    fun clearCache() {
        set(KEY_ADAPT_VERSION, "0")
        set(KEY_RULES_HASH, "")
        set(KEY_CLAZZ_JSON, "")
    }

    /**
     * 将适配结果持久化到 [DataUtils]。
     *
     * @param versionCode 目标应用 versionCode
     * @param rulesHash 规则指纹
     * @param map 规则名到 [ClazzResult] 的映射
     */
    private fun saveCache(versionCode: Long, rulesHash: String, map: HashMap<String, ClazzResult>) {
        set(KEY_ADAPT_VERSION, versionCode.toString())
        set(KEY_RULES_HASH, rulesHash)
        set(KEY_CLAZZ_JSON, AdaptationJson.encodeClazzMap(map))
    }
}
