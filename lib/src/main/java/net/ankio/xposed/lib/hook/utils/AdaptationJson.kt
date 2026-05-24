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

import kotlinx.serialization.json.Json
import net.ankio.xposed.lib.dex.result.ClazzResult

/**
 * [ClazzResult] 映射与 JSON 之间的序列化桥接。
 *
 * 供 [AdaptationUtils] 将 Dex 适配结果持久化到 [DataUtils]（SharedPreferences）。
 */
internal object AdaptationJson {

    /** kotlinx.serialization 配置：忽略未知字段，编码默认值 */
    val instance: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * 将规则名 → [ClazzResult] 映射编码为 JSON 字符串。
     *
     * @param map 适配结果
     * @return JSON 文本
     */
    fun encodeClazzMap(map: Map<String, ClazzResult>): String =
        instance.encodeToString(map)

    /**
     * 从 JSON 字符串解码适配结果映射。
     *
     * @param json [encodeClazzMap] 产生的 JSON；空或非法时由调用方处理异常
     * @return 可变的规则名 → [ClazzResult] 映射
     */
    fun decodeClazzMap(json: String): HashMap<String, ClazzResult> =
        HashMap(instance.decodeFromString<Map<String, ClazzResult>>(json))
}
