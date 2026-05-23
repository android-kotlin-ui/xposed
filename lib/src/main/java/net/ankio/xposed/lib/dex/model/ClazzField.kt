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
 * 字段匹配规则。
 *
 * 用于描述待查找类中的字段特征。字段名与类型均可选填；
 * 为空时表示该维度不参与匹配。
 */
data class ClazzField(
    /** 字段名，为空则忽略名称条件 */
    val name: String = "",
    /** 字段类型的 Java 全限定名，例如 `java.lang.String`，为空则忽略类型条件 */
    val type: String = "",
)
