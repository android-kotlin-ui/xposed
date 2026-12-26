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

package net.ankio.xposed.lib.hook.utils

import android.app.Application
import android.widget.Toast
import net.ankio.xposed.lib.log.Logger
import net.ankio.xposed.lib.hook.utils.CoroutineUtils.Companion.withMain

/**
 * 目标应用进程内的 UI 提示工具。
 *
 * 依赖 [AppRuntime.application] 显示 Toast，并在主线程执行。
 */
object MessageUtils {

    /** 实际的显示方式，在主线程调用；默认原生长 Toast，模块可替换成自己的样式。 */
    var show: (Application, String) -> Unit = { application, msg ->
        Toast.makeText(application, msg, Toast.LENGTH_LONG).show()
    }

    /**
     * 用 [show] 在目标应用中弹出提示，并写入 INFO 日志。
     *
     * [AppRuntime.application] 为 `null` 时不执行。
     *
     * @param msg 提示文案
     */
    fun toast(msg: String) {
        val application = AppRuntime.application ?: return
        withMain {
            show(application, msg)
            Logger.i("Toast: $msg")
        }
    }
}
