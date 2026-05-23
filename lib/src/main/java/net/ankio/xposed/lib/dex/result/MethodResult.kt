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
 * 方法查找结果。
 *
 * 表示一条方法规则在目标类上匹配成功后，运行时实际应使用的方法名。
 */
@Serializable
data class MethodResult(
    /** 运行时方法名；构造函数场景下为类的全限定名 */
    val methodName: String,
)
