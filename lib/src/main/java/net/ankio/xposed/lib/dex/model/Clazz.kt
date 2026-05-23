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
 * 类查找规则。
 *
 * 描述一条在 APK dex 中定位目标类的完整条件，由 [net.ankio.xposed.lib.dex.Dex.findClazz] 消费。
 * 多个条件之间为「与」关系：全部满足才算命中。
 */
data class Clazz(
    /**
     * 规则标识名，仅用于结果映射的键，与 dex 中的实际类名无关。
     * 命中后可通过该键从返回的 `HashMap` 中取出 [net.ankio.xposed.lib.dex.result.ClazzResult]。
     */
    val name: String = "",
    /** 类中必须存在的字段规则列表，为空则忽略字段条件 */
    val fields: List<ClazzField> = listOf(),
    /** 类中必须存在的方法规则列表，为空则忽略方法条件 */
    val methods: List<ClazzMethod> = listOf(),
    /** 类全限定名的正则表达式，为空则不对类名做限制 */
    val nameRule: String = "",
    /**
     * 类种类约束。可选值：
     * - `interface`：接口
     * - `abstract`：抽象类
     * - `enum`：枚举
     * - 空字符串：不限制
     */
    val type: String = "",
    /** 类字节码（全部方法）中必须出现的字符串常量列表，全部命中才算匹配 */
    val strings: List<String> = listOf(),
)
