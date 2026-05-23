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

package net.ankio.xposed.lib.log

/**
 * 日志接口，供外部应用注入自己的日志实现。
 *
 * 库内部通过 [Logger] 伴生对象转发日志，宿主在启动时调用 [install] 注入实现即可。
 *
 * 使用示例：
 * ```
 * Logger.install(myLogger)
 * Logger.d("hello")
 * ```
 */
interface Logger {

    /** 输出 DEBUG 级别日志 */
    fun d(msg: String)

    /** 输出 INFO 级别日志 */
    fun i(msg: String)

    /** 输出 WARN 级别日志 */
    fun w(msg: String)

    /**
     * 输出 ERROR 级别日志。
     *
     * @param msg 错误描述
     * @param tr 关联异常，可为 `null`
     */
    fun e(msg: String, tr: Throwable? = null)

    /**
     * 以异常信息为描述输出 ERROR 日志。
     *
     * @param tr 异常对象
     */
    fun e(tr: Throwable) = e(tr.message ?: "Unknown error", tr)

    /**
     * 默认日志入口，将调用转发给已安装的 [delegate] 实现。
     */
    companion object : Logger {
        private var delegate: Logger = NoOpLogger

        /**
         * 安装自定义日志实现，替换默认的 [NoOpLogger]（写入 [android.util.Log]）。
         *
         * @param logger 宿主提供的日志实现
         */
        fun install(logger: Logger) {
            delegate = logger
        }

        /** @see Logger.d */
        override fun d(msg: String) = delegate.d(msg)

        /** @see Logger.i */
        override fun i(msg: String) = delegate.i(msg)

        /** @see Logger.w */
        override fun w(msg: String) = delegate.w(msg)

        /** @see Logger.e */
        override fun e(msg: String, tr: Throwable?) = delegate.e(msg, tr)
    }
}
