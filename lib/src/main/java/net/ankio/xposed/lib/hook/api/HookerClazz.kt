/*
 * Copyright (C) 2025 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-3.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *   limitations under the License.
 */

package net.ankio.xposed.lib.hook.api

import net.ankio.xposed.lib.hook.utils.AppRuntime
import net.ankio.xposed.lib.dex.model.Clazz

/**
 * 基于 Dex 适配结果的 Hook 类/方法解析基类。
 *
 * 子类声明 [rule]（与 [HookerManifest.rules] 中某条规则的 [Clazz.name] 对应），
 * 适配完成后通过 [clazz]、[method] 获取运行时真实类名与方法名，供 [net.ankio.xposed.lib.hook.hook.Hooker] 使用。
 */
abstract class HookerClazz {

    /** 本 Hooker 对应的 Dex 查找规则 */
    abstract var rule: Clazz

    /** 当前命中的 [HookerManifest] */
    private val manifest by lazy {
        AppRuntime.manifest
    }

    /**
     * 按规则名从 [HookerManifest.clazz] 加载 [Class]，失败返回 `null`。
     *
     * @param name 规则标识，对应 [Clazz.name]
     * @return 加载成功的 [Class]，未命中或加载失败时为 `null`
     */
    private fun clazzOrNull(name: String): Class<*>? {
        val result = manifest.clazz[name] ?: return null
        return runCatching { AppRuntime.classLoader.loadClass(result.clazzName) }.getOrNull()
    }

    /**
     * 根据当前子类 JVM 类名作为规则名，获取对应的 [Class]。
     *
     * @return 运行时 [Class]
     * @throws IllegalStateException 规则未命中或类加载失败
     */
    fun clazz(): Class<*> {
        val name = this::class.java.name ?: error("Class name cannot be null")
        return clazz(name)
    }

    /**
     * 根据当前子类 JVM 类名作为规则名，获取指定逻辑方法名的运行时方法名。
     *
     * @param name [ClazzMethod.findName] 或规则内方法键名
     * @return 混淆后的实际方法名
     * @throws IllegalStateException 类或方法未找到
     */
    fun method(name: String): String {
        val clazz = this::class.java.name ?: error("Class name cannot be null")
        return method(clazz, name)
    }

    /**
     * 按规则名 [name] 获取 [Class]。
     *
     * @param name 规则标识，对应 [Clazz.name]
     * @return 运行时 [Class]
     * @throws IllegalStateException 未命中适配结果
     */
    fun clazz(name: String): Class<*> {
        return clazzOrNull(name)
            ?: error("Class not found: $name for ${manifest.packageName}")
    }

    /**
     * 获取指定规则类下、指定逻辑方法名对应的运行时方法名。
     *
     * @param clazzName 规则类标识（[Clazz.name]）
     * @param methodName 方法结果键（[net.ankio.xposed.lib.dex.model.ClazzMethod.findName]）
     * @return 运行时方法名
     * @throws IllegalStateException 类或方法未在 [HookerManifest.clazz] 中
     */
    fun method(clazzName: String, methodName: String): String {
        val clazzResult = manifest.clazz[clazzName] ?: error("Class not found: $clazzName")
        val method = clazzResult.methodResults[methodName]
            ?: error("Method not found: $clazzName->$methodName")
        return method.methodName
    }
}
