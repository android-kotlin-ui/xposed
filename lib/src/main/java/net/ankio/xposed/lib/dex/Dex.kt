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

import net.ankio.xposed.lib.log.Logger
import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.model.ClazzField
import net.ankio.xposed.lib.dex.model.ClazzMethod
import net.ankio.xposed.lib.dex.result.ClazzResult
import net.ankio.xposed.lib.dex.result.MethodResult
import org.jf.dexlib2.dexbacked.DexBackedClassDef
import org.jf.dexlib2.dexbacked.DexBackedDexFile
import java.io.BufferedInputStream
import java.lang.reflect.Modifier
import java.util.zip.ZipFile

/**
 * Dex 类查找工具。
 *
 * 从 APK（ZIP）中解析 dex，按 [Clazz] 规则批量定位混淆后的类与方法。
 * 优先使用 dex 元数据预过滤，仅在必要时通过 [ClassLoader] 反射加载类。
 */
object Dex {

    /**
     * 输出调试日志。
     *
     * @param msg 日志内容，会自动加上 `[DEX]` 前缀
     */
    fun print(msg: String) {
        Logger.d("[DEX] $msg")
    }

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
     * @param classLoader 用于加载候选类以完成反射校验的 ClassLoader
     * @param rules 类查找规则列表
     * @param onProgress 进度回调：`(已找到数, 规则总数, 刚命中的规则名)`
     * @return 键为 [Clazz.name]，值为对应查找结果
     */
    fun findClazz(
        path: String,
        classLoader: ClassLoader,
        rules: List<Clazz>,
        onProgress: ((found: Int, total: Int, ruleName: String) -> Unit)? = null,
    ): HashMap<String, ClazzResult> {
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

                    val result = if (compiled.rule.needsReflection()) {
                        matchWithReflection(classDef, className, compiled.rule, classLoader)
                    } else {
                        val methods = classDef.buildMethodResultsFromDex(compiled.rule)
                            ?: continue
                        ClazzResult(className, methods)
                    } ?: continue

                    results[compiled.rule.name] = result
                    iterator.remove()
                    onProgress?.invoke(results.size, rules.size, compiled.rule.name)
                }
            }
        }

        return results
    }

    /**
     * 通过反射对已通过 dex 预检的候选类做完整规则校验。
     *
     * @param classDef dex 类定义，用于提取方法内字符串常量
     * @param className Java 全限定类名
     * @param rule 类查找规则
     * @param classLoader 类加载器
     * @return 匹配成功返回 [ClazzResult]，否则 `null`
     */
    private fun matchWithReflection(
        classDef: DexBackedClassDef,
        className: String,
        rule: Clazz,
        classLoader: ClassLoader,
    ): ClazzResult? {
        val clazz = runCatching { classLoader.loadClass(className) }.getOrNull() ?: return null

        val matchType = rule.type.isEmpty() || when (rule.type) {
            "interface" -> clazz.isInterface
            "abstract" -> Modifier.isAbstract(clazz.modifiers)
            "enum" -> clazz.isEnum
            else -> true
        }
        if (!matchType) return null

        if (rule.type == "enum" && clazz.isEnum) {
            val enumConstants = clazz.enumConstants ?: return null
            val matchEnumFields = rule.fields.all { field ->
                enumConstants.any { enumConstant ->
                    (enumConstant as Enum<*>).name == field.name
                }
            }
            if (matchEnumFields) {
                return ClazzResult(clazz.name)
            }
        }

        val matchFields = rule.fields.isEmpty() || rule.fields.all { findFieldIsExist(clazz, it) }
        if (!matchFields) return null

        val methods = HashMap<String, MethodResult>()
        val matchMethods = rule.methods.isEmpty() || rule.methods.all { method ->
            val m = findMethodIsExist(clazz, method, classDef) ?: return null
            if (method.findName.isNotEmpty()) {
                methods[method.findName] = m
            }
            true
        }
        if (!matchMethods) return null

        return ClazzResult(clazz.name, methods)
    }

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
     * 判断已加载的类中是否存在满足 [field] 规则的字段。
     *
     * @param clazz 已加载的类
     * @param field 字段匹配规则
     * @return 是否存在匹配字段
     */
    private fun findFieldIsExist(
        clazz: Class<*>,
        field: ClazzField,
    ): Boolean {
        if (field.name.isEmpty() && field.type.isEmpty()) return false
        return runCatching {
            clazz.declaredFields.any { f ->
                val matchName = field.name.isEmpty() || f.name == field.name
                val matchType = field.type.isEmpty() || f.type.name == field.type
                matchName && matchType
            }
        }.getOrElse { false }
    }

    /**
     * 在已加载的类中查找满足规则的方法名。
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

    /**
     * 判断已加载的类中是否存在满足 [clazzMethod] 规则的方法。
     *
     * 支持构造函数（[ClazzMethod.name] 为 `constructor`）及方法体内字符串常量校验。
     *
     * @param clazz 已加载的类
     * @param clazzMethod 方法匹配规则
     * @param classDef dex 类定义，用于字符串常量提取
     * @return 匹配成功返回 [MethodResult]，否则 `null`
     */
    private fun findMethodIsExist(
        clazz: Class<*>,
        clazzMethod: ClazzMethod,
        classDef: DexBackedClassDef,
    ): MethodResult? {
        if (clazzMethod.name.isEmpty() && clazzMethod.returnType.isEmpty() &&
            clazzMethod.modifiers.isEmpty() && clazzMethod.parameters.isEmpty()
        ) {
            return null
        }

        return runCatching {
            if (clazzMethod.name == "constructor") {
                clazz.declaredConstructors.forEach { constructor ->
                    if (clazzMethod.parameters.isEmpty() ||
                        (constructor.parameters.size == clazzMethod.parameters.size &&
                            constructor.parameters.mapIndexed { index, param ->
                                param.type.name == clazzMethod.parameters[index].type
                            }.all { it })
                    ) {
                        return MethodResult(constructor.name)
                    }
                }
                return null
            }
            clazz.declaredMethods.forEach { method ->
                val matchName = clazzMethod.name.isEmpty() || method.name == clazzMethod.name
                if (!matchName) return@forEach
                val matchReturnType =
                    clazzMethod.returnType.isEmpty() || method.returnType.name == clazzMethod.returnType
                if (!matchReturnType) return@forEach
                val matchModifiers =
                    clazzMethod.modifiers.isEmpty() || method.modifiers.toString() == clazzMethod.modifiers
                if (!matchModifiers) return@forEach
                val matchParameters = clazzMethod.parameters.isEmpty() || (
                    method.parameters.size == clazzMethod.parameters.size &&
                        method.parameters.mapIndexed { index, param ->
                            param.type.name == clazzMethod.parameters[index].type
                        }.all { it }
                    )
                if (!matchParameters) return@forEach

                if (clazzMethod.strings.isNotEmpty()) {
                    val strings = classDef.getMethodStrings(method)
                    val matchString = clazzMethod.strings.all { required ->
                        strings.any { it == required }
                    }
                    if (!matchString) return@forEach
                }
                return MethodResult(method.name)
            }
            null
        }.getOrElse { null }
    }
}
