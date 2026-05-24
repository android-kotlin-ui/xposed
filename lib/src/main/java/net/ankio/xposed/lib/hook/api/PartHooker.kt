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

package net.ankio.xposed.lib.hook.api

import net.ankio.xposed.lib.hook.utils.AppRuntime

/**
 * 功能级 Hook 单元基类。
 *
 * 一个 [HookerManifest] 可挂载多个 [PartHooker]，由 [net.ankio.xposed.lib.hook.App] 依次调用 [hook]，
 * 便于按功能拆分 Hook 逻辑并单独捕获异常。
 */
abstract class PartHooker {

    /** 当前命中的 [HookerManifest]，懒加载自 [AppRuntime] */
    protected val manifest by lazy { AppRuntime.manifest }

    /**
     * 注册本功能相关的 Xposed Hook。
     *
     * 默认空实现；子类覆盖并在其中调用 [net.ankio.xposed.lib.hook.hook.Hooker] 等 API。
     */
    open fun hook() {}
}
