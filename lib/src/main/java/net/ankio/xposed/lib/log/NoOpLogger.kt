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
 * 空日志实现，不输出任何内容。
 *
 * 作为 [Logger] 的默认 [delegate]，在未调用 [Logger.install] 时使用。
 */
object NoOpLogger : Logger {

    /** @see Logger.d */
    override fun d(msg: String) = Unit

    /** @see Logger.i */
    override fun i(msg: String) = Unit

    /** @see Logger.w */
    override fun w(msg: String) = Unit

    /** @see Logger.e */
    override fun e(msg: String, tr: Throwable?) = Unit
}
