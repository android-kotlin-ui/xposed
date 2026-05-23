/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.lib.hook.utils

import kotlinx.serialization.json.Json
import net.ankio.xposed.lib.dex.result.ClazzResult

internal object AdaptationJson {

    val instance: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeClazzMap(map: Map<String, ClazzResult>): String =
        instance.encodeToString(map)

    fun decodeClazzMap(json: String): HashMap<String, ClazzResult> =
        HashMap(instance.decodeFromString<Map<String, ClazzResult>>(json))
}
