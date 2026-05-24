/*
 * Copyright (C) 2024 ankio(ankio@ankio.net)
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

package net.ankio.xposed.lib.hook.ui

import android.app.Activity
import android.view.View
import de.robv.android.xposed.XposedHelpers

/**
 * 通过目标应用 R 类反射解析资源 ID 并 [findViewById] 的工具。
 *
 * 适用于 Hook 目标应用自定义布局、无法直接引用其 R 资源的场景。
 */
object ViewUtils {

    /**
     * 从 [View] 上按资源 ID 名查找子 View。
     *
     * @param rClass 目标应用 R 类全名，例如 `com.example.app.R$id`
     * @param obj 父 [View]
     * @param classLoader 用于加载 [rClass] 的 ClassLoader
     * @param id R 类中的静态 int 字段名，例如 `tv_title`
     * @return [findViewById] 结果
     */
    fun getViewById(
        rClass: String,
        obj: View,
        classLoader: ClassLoader,
        id: String,
    ): View {
        val clazz = classLoader.loadClass(rClass)
        val resourceId = clazz.getField(id).getInt(null)
        return XposedHelpers.callMethod(
            obj,
            "findViewById",
            resourceId,
        ) as View
    }

    /**
     * 从 [Activity] 上按资源 ID 名查找 View。
     *
     * @param rClass 目标应用 R 类全名，例如 `com.example.app.R$id`
     * @param obj 目标 [Activity]
     * @param classLoader 用于加载 [rClass] 的 ClassLoader
     * @param id R 类中的静态 int 字段名
     * @return [findViewById] 结果
     */
    fun getViewById(
        rClass: String,
        obj: Activity,
        classLoader: ClassLoader,
        id: String,
    ): View {
        val clazz = classLoader.loadClass(rClass)
        val resourceId = clazz.getField(id).getInt(null)
        return XposedHelpers.callMethod(
            obj,
            "findViewById",
            resourceId,
        ) as View
    }
}
