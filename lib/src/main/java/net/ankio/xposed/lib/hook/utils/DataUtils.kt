/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.lib.hook.utils

import android.content.Context
import net.ankio.xposed.lib.hook.App

object DataUtils {

    private fun prefs() =
        AppRuntime.application?.getSharedPreferences(App.TAG, Context.MODE_PRIVATE)

    fun set(key: String, value: String) {
        if (AppRuntime.manifest.packageName == "android" || AppRuntime.application == null) return
        prefs()?.edit()?.putString(key, value)?.apply()
    }

    fun get(key: String, def: String = ""): String {
        if (AppRuntime.manifest.packageName == "android" || AppRuntime.application == null) return def
        return prefs()?.getString(key, def) ?: def
    }

    fun configString(key: String, def: String = ""): String = get(key, def)

    fun configBoolean(key: String, def: Boolean = false): Boolean {
        val raw = get(key, "")
        return if (raw.isEmpty()) def else raw.toBooleanStrictOrNull() ?: def
    }
}
