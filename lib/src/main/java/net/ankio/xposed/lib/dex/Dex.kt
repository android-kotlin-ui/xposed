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

package net.ankio.xposed.lib.dex

import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.model.ClazzField
import net.ankio.xposed.lib.dex.model.ClazzMethod
import net.ankio.xposed.lib.dex.result.ClazzResult
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import java.io.BufferedInputStream
import java.util.zip.ZipFile

/**
 * Dex 类查找工具。
 *
 * 从 APK（ZIP）中解析 dex，按 [Clazz] 规则批量定位混淆后的类与方法。
 * 全部条件都在 dex 元数据上匹配，只有枚举常量名需要通过 [ClassLoader] 加载类。
 */
object Dex {

    /** APK 路径到已解析 dex 文件列表的缓存 */
    private val dexCache = mutableMapOf<String, List<DexBackedDexFile>>()

    /**
     * 清空 dex 解析缓存。
     *
     * 在需要扫描不同 APK 路径时调用，避免复用上一份解析结果。
     */
    fun clearDexCache() {
        dexCache.clear()
    }

    /**
     * 获取 APK 中全部 dex 文件，带缓存。
     *
     * @param file APK 或 ZIP 文件路径
     * @return 解析后的 dex 文件列表
     */
    private fun getAllDexFiles(file: String): List<DexBackedDexFile> =
        dexCache.getOrPut(file) { loadDexFilesFromApk(file) }

    /**
     * 从 APK 压缩包中加载所有 `.dex` 条目。
     *
     * @param file APK 文件路径
     * @return dex 文件列表
     */
    private fun loadDexFilesFromApk(file: String): List<DexBackedDexFile> {
        val dexFiles = mutableListOf<DexBackedDexFile>()
        ZipFile(file).use { zipFile ->
            for (entry in zipFile.entries()) {
                if (!entry.name.endsWith(".dex")) continue
                val dexFile = DexBackedDexFile.fromInputStream(
                    null,
                    BufferedInputStream(zipFile.getInputStream(entry)),
                )
                dexFiles.add(dexFile)
            }
        }
        return dexFiles
    }

    /**
     * 预编译后的类查找规则。
     *
     * @property rule 原始规则
     * @property namePattern 预编译的类名正则，为空表示不限制类名
     */
    private data class CompiledRule(
        val rule: Clazz,
        val namePattern: Regex?,
    ) {
        /**
         * 判断类全限定名是否满足 [namePattern]。
         *
         * @param className Java 全限定类名
         * @return 是否匹配
         */
        fun matchesName(className: String): Boolean =
            namePattern?.matches(className) != false
    }

    /**
     * 在 APK 中按规则批量查找类。
     *
     * 遍历所有 dex 中的类定义，对每条尚未命中的规则进行匹配。
     * 全部规则找到后提前结束扫描。
     *
     * @param path APK 文件路径
     * @param classLoader 用于加载枚举候选类的 ClassLoader
     * @param rules 类查找规则列表，[Clazz.name] 不可重复
     * @param onProgress 进度回调：`(已找到数, 规则总数, 刚命中的规则名)`
     * @return 键为 [Clazz.name]，值为对应查找结果
     */
    fun findClazz(
        path: String,
        classLoader: ClassLoader,
        rules: List<Clazz>,
        onProgress: ((found: Int, total: Int, ruleName: String) -> Unit)? = null,
    ): HashMap<String, ClazzResult> {
        require(rules.distinctBy { it.name }.size == rules.size) { "规则 name 不可重复或漏填" }
        val results = HashMap<String, ClazzResult>()
        val pending = rules.map { rule ->
            CompiledRule(
                rule,
                rule.nameRule.takeIf { it.isNotEmpty() }?.let { Regex(it) },
            )
        }.toMutableList()

        getAllDexFiles(path).forEach files@ { file ->
            if (pending.isEmpty()) return@files
            for (classDef in file.classes) {
                if (pending.isEmpty()) break
                val className = dexClassName(classDef)
                val iterator = pending.iterator()
                while (iterator.hasNext()) {
                    val compiled = iterator.next()
                    if (!compiled.matchesName(className)) continue
                    if (!classDef.passesDexPreCheck(compiled.rule)) continue

                    val methods = classDef.buildMethodResultsFromDex(compiled.rule) ?: continue
                    if (compiled.rule.matchesEnumConstants() &&
                        !hasEnumConstants(className, compiled.rule, classLoader)
                    ) continue

                    results[compiled.rule.name] = ClazzResult(className, methods)
                    iterator.remove()
                    onProgress?.invoke(results.size, rules.size, compiled.rule.name)
                }
            }
        }

        return results
    }

    /**
     * 判断枚举类是否包含规则要求的全部常量；按常量名匹配，不受字段混淆影响。
     *
     * 加载候选类可能因依赖缺失抛出 [LinkageError]，视为不匹配并继续扫描。
     */
    private fun hasEnumConstants(className: String, rule: Clazz, classLoader: ClassLoader): Boolean =
        runCatching {
            val names = classLoader.loadClass(className).enumConstants.orEmpty()
                .map { (it as Enum<*>).name }
            names.containsAll(rule.fields.map { it.name })
        }.getOrDefault(false)

    /**
     * 在已加载的类中查找满足规则的字段，并返回实际字段名。
     *
     * @param clazz 已加载的类
     * @param field 字段匹配规则
     * @return 命中的字段名；未找到返回空字符串
     */
    fun findField(
        clazz: Class<*>,
        field: ClazzField,
    ): String {
        for (f in clazz.declaredFields) {
            if (field.type.isNotEmpty() && f.type.name != field.type) continue
            if (field.name.isNotEmpty() && f.name != field.name) continue
            return f.name
        }
        return ""
    }

    /**
     * 在已加载的类中查找满足规则的方法名。
     *
     * 只使用 `regex`、`returnType`、`modifiers`、`parameters`；`name` 和 `strings` 不参与匹配。
     *
     * @param clazz 已加载的类
     * @param clazzMethod 方法匹配规则
     * @return 命中的方法名；未找到返回空字符串
     */
    fun findMethod(
        clazz: Class<*>,
        clazzMethod: ClazzMethod,
    ): String {
        val namePattern = clazzMethod.regex.takeIf { it.isNotEmpty() }?.let { Regex(it) }
        return runCatching {
            clazz.declaredMethods.firstOrNull { method ->
                val matchName = namePattern?.matches(method.name) != false
                val matchReturnType =
                    clazzMethod.returnType.isEmpty() || method.returnType.name == clazzMethod.returnType
                val matchModifiers =
                    clazzMethod.modifiers.isEmpty() || method.modifiers.toString() == clazzMethod.modifiers
                val matchParameters = clazzMethod.parameters.isEmpty() || (
                    method.parameters.size == clazzMethod.parameters.size &&
                        method.parameters.mapIndexed { index, param ->
                            param.type.name == clazzMethod.parameters[index].type
                        }.all { it }
                    )
                matchName && matchReturnType && matchModifiers && matchParameters
            }?.name.orEmpty()
        }.getOrElse { "" }
    }
}
