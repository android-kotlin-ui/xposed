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

import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.ankio.xposed.lib.hook.App.Companion.TAG

/**
 * 库内共享协程调度器。
 *
 * 提供进程级单例 [CoroutineScope]（[SupervisorJob] + 统一异常日志），
 * 供 [AdaptationUtils]、[MessageUtils]、[AdaptationProgressDialog] 等切换 IO/Main 线程。
 */
class CoroutineUtils {

    /** 根 Job；使用 [SupervisorJob] 避免子协程失败取消整个作用域 */
    private var job: Job = SupervisorJob()

    /** 未捕获协程异常时写入 Logcat（标签 [TAG]） */
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, throwable.message + "\n" + throwable.stackTraceToString())
    }

    /** 默认协程作用域 */
    private var scope: CoroutineScope = CoroutineScope(job + exceptionHandler)

    /**
     * 在指定 [dispatcher] 上启动协程。
     *
     * @param dispatcher 调度器，如 [Dispatchers.IO]、[Dispatchers.Main]
     * @param block 协程体
     */
    fun launch(dispatcher: CoroutineDispatcher, block: suspend CoroutineScope.() -> Unit) {
        scope.launch(dispatcher) { block() }
    }

    /**
     * 在默认调度器（Main）上启动协程。
     *
     * @param block 协程体
     */
    fun launch(block: suspend CoroutineScope.() -> Unit) {
        scope.launch { block() }
    }

    /** 取消根 Job 及所有子协程。 */
    fun cancel() {
        job.cancel()
    }

    companion object {
        private val instance by lazy { CoroutineUtils() }

        /**
         * 在 [Dispatchers.IO] 上启动协程。
         *
         * @param block 协程体（Dex 扫描、文件 IO 等）
         */
        fun withIO(block: suspend CoroutineScope.() -> Unit) {
            instance.launch(Dispatchers.IO, block)
        }

        /**
         * 在 [Dispatchers.Main] 上启动协程。
         *
         * @param block 协程体（Toast、Dialog 等 UI 操作）
         */
        fun withMain(block: suspend CoroutineScope.() -> Unit) {
            instance.launch(Dispatchers.Main, block)
        }
    }
}
