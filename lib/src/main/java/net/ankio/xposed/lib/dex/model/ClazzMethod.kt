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

package net.ankio.xposed.lib.dex.model

/**
 * 方法匹配规则。
 *
 * 用于在类查找流程中描述目标方法的特征，支持按名称、返回值、修饰符、
 * 参数列表、方法体内字符串常量等维度进行匹配。
 */
data class ClazzMethod(
    /** 方法名；构造函数请填写 `constructor` */
    val name: String = "",
    /** 返回值类型的 Java 全限定名，为空则忽略 */
    val returnType: String = "",
    /**
     * 方法修饰符的字符串形式，需与 [java.lang.reflect.Method.getModifiers] 的 `toString()` 结果一致；
     * 为空则忽略。指定此项时将强制走反射匹配路径。
     */
    val modifiers: String = "",
    /** 参数列表，按声明顺序排列；为空则忽略参数匹配 */
    val parameters: List<ClazzField> = listOf(),
    /** 方法名的正则表达式，用于 [net.ankio.xposed.lib.dex.Dex.findMethod]；为空则忽略 */
    val regex: String = "",
    /** 方法字节码中必须出现的字符串常量列表，全部命中才算匹配 */
    val strings: List<String> = listOf(),
    /**
     * 命中后写入结果映射的键名。
     * 非空时，匹配成功的方法会以该键存入 [net.ankio.xposed.lib.dex.result.ClazzResult.methodResults]。
     */
    val findName: String = "",
)
