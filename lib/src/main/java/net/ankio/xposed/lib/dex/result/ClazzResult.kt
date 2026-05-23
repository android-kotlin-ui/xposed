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

package net.ankio.xposed.lib.dex.result

import kotlinx.serialization.Serializable

/**
 * 类查找结果。
 *
 * 表示一条 [net.ankio.xposed.lib.dex.model.Clazz] 规则匹配成功后，
 * 在运行时实际应使用的类名及关联方法信息。
 */
@Serializable
data class ClazzResult(
    /** 运行时类的全限定名 */
    val clazzName: String,
    /**
     * 方法查找结果映射。
     * 键为规则中 [net.ankio.xposed.lib.dex.model.ClazzMethod.findName] 指定的名称，
     * 值为对应方法的 [MethodResult]。
     */
    val methodResults: HashMap<String, MethodResult> = hashMapOf(),
)
